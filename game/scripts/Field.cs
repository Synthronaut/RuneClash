using System;
using System.Collections.Generic;

namespace RuneClash.Sim;

public readonly record struct TilePos(int X, int Y)
{
    public int Chebyshev(TilePos other) => Math.Max(Math.Abs(X - other.X), Math.Abs(Y - other.Y));
}

public static class MapLayout
{
    public const int TickMs = 600;
    public static readonly TilePos[] Bases = { new(-42, 32), new(42, -32) };

    public static readonly TilePos[][] Lanes =
    {
        new[] { Bases[0], new TilePos(-42, 8), new TilePos(-39, -24), new TilePos(-31, -40), new TilePos(0, -36), Bases[1] },
        new[] { Bases[0], new TilePos(-20, 14), new TilePos(0, 0), new TilePos(20, -14), Bases[1] },
        new[] { Bases[0], new TilePos(0, 36), new TilePos(31, 40), new TilePos(39, 24), new TilePos(42, -8), Bases[1] },
    };

    // Clip the corners beyond the two settlements. Keep the side lanes inside.
    public static bool Inside(TilePos p) =>
        Math.Abs(p.X)<=53 && Math.Abs(p.Y)<=49 &&
        Math.Abs(p.X-p.Y)<=91 && Math.Abs(p.X+p.Y)<=87;
    public static bool River(TilePos p) => Math.Abs(p.X-p.Y)<=3;
    public static bool Crossing(TilePos p) =>
        Math.Abs(p.X+p.Y)<=5 || Math.Abs(Math.Abs(p.X+p.Y)-72)<=5;
}

public class Field
{
    private static readonly (int Dx, int Dy)[] Directions =
    {
        (-1, 0), (1, 0), (0, 1), (0, -1),
        (-1, 1), (1, 1), (-1, -1), (1, -1),
    };

    private readonly HashSet<TilePos> _blocked = new();

    public bool Open(TilePos p) => MapLayout.Inside(p) && !_blocked.Contains(p);

    public void Block(TilePos p, bool solid = true)
    {
        if (solid) _blocked.Add(p);
        else _blocked.Remove(p);
    }

    public bool Allows(TilePos a, TilePos b)
    {
        if (!Open(b) || a.Chebyshev(b) != 1) return false;
        return a.X == b.X || a.Y == b.Y ||
               (Open(new TilePos(b.X, a.Y)) && Open(new TilePos(a.X, b.Y)));
    }

    public List<TilePos>? Route(TilePos start, TilePos end)
    {
        if (!Open(start) || !Open(end)) return null;
        if(start==end)return new List<TilePos>();
        var queue = new PriorityQueue<TilePos,(int,int,int)>();
        var cost=new Dictionary<TilePos,int>();
        int order=0;
        var parent = new Dictionary<TilePos, TilePos?>();
        queue.Enqueue(start,(0,0,order++));
        cost[start]=0;
        parent[start] = null;

        while (queue.Count > 0)
        {
            var a = queue.Dequeue();
            if (a == end)
            {
                var path = new List<TilePos>();
                for (TilePos? cur = a; cur is not null && cur != start; cur = parent[cur.Value])
                    path.Add(cur.Value);
                path.Reverse();
                return path;
            }

            foreach (var (dx, dy) in Directions)
            {
                var b = new TilePos(a.X + dx, a.Y + dy);
                if (!Allows(a,b))continue;
                int g=cost[a]+1;
                if(cost.TryGetValue(b,out var old) && old<=g)continue;
                parent[b] = a;
                cost[b]=g;
                int h=b.Chebyshev(end);
                queue.Enqueue(b,(g+h,Math.Abs(b.X-end.X)+Math.Abs(b.Y-end.Y),order++));
            }
        }
        return null;
    }
}

public class Walker
{
    private readonly Field _field;
    private List<TilePos> _path = new();
    private readonly List<TilePos> _trace = new();
    private TilePos? _destination;
    private double _elapsedMs;

    public bool Running { get; set; } = true;
    public TilePos Tile { get; private set; }
    public TilePos? Destination => _destination;
    public bool Moving => _trace.Count > 1;
    public bool Striding => _trace.Count > 2;

    public Walker(Field field, TilePos? spawn = null)
    {
        _field = field;
        var s = spawn ?? MapLayout.Bases[0];
        if (!field.Open(s)) throw new ArgumentException("Invalid spawn tile");
        Tile = s;
        _trace.Add(Tile);
    }

    public bool MoveTo(TilePos target)
    {
        var path = _field.Route(Tile, target);
        if (path is null) return false;
        _path = path;
        _destination = path.Count > 0 ? path[^1] : null;
        return true;
    }

    public void Tick()
    {
        _trace.Clear();
        _trace.Add(Tile);
        int steps = Running ? 2 : 1;
        for (int i = 0; i < steps && _path.Count > 0; i++)
        {
            if (!_field.Allows(Tile, _path[0]))
            {
                if (_destination is null) break;
                _path = _field.Route(Tile, _destination.Value) ?? new List<TilePos>();
                if (_path.Count == 0) break;
            }
            Tile = _path[0];
            _path.RemoveAt(0);
            _trace.Add(Tile);
        }
        if (_path.Count == 0) _destination = null;
    }

    // Predict only the next validated step. Simulation tile changes still happen at 600 ms.
    public TilePos? NextStep=>_path.Count==0?null:_path[0];
    public (float X,float Y) PredictedPosition(float progress)
    {
        int n=Math.Min(Running?2:1,_path.Count);
        if(n==0)return (Tile.X,Tile.Y);
        float u=Math.Clamp(progress,0,1)*n;
        int k=Math.Min((int)u,n-1);
        var a=k==0?Tile:_path[k-1];var b=_path[k];
        return (a.X+(b.X-a.X)*(u-k),a.Y+(b.Y-a.Y)*(u-k));
    }

    public void Advance(double ms)
    {
        _elapsedMs += ms;
        while (_elapsedMs >= MapLayout.TickMs)
        {
            Tick();
            _elapsedMs -= MapLayout.TickMs;
        }
    }

    public (float X, float Y) InterpolatedPosition(float progress=-1)
    {
        if (_trace.Count <= 1) return (Tile.X, Tile.Y);
        double t = (progress<0?_elapsedMs / MapLayout.TickMs:progress) * (_trace.Count - 1);
        int i = Math.Min((int)Math.Floor(t), _trace.Count - 1);
        var a = _trace[i];
        var b = i + 1 < _trace.Count ? _trace[i + 1] : a;
        float frac = (float)(t - i);
        return (a.X + (b.X - a.X) * frac, a.Y + (b.Y - a.Y) * frac);
    }
}
