package colony;

import java.lang.reflect.Array;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;

/** Replay status changes without a live server. Input must be a completed control fixture. */
public final class ControlReplay {
    private static int token;
    private static int reads;

    private static <T> T fake(Class<T> type, Player player) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (self, method, args) -> {
            switch (method.getName()) {
                case "getGameState": return GameState.LOGGED_IN;
                case "getLocalPlayer": return player;
                case "getVarpValue":
                    if (Integer.valueOf(3999).equals(args[0])) {
                        reads++;
                        return token;
                    }
            }
            Class<?> result = method.getReturnType();
            return result.isPrimitive() && result != void.class ? Array.get(Array.newInstance(result, 1), 0) : null;
        }));
    }

    private static void require(boolean ok, String error) {
        if (!ok) throw new AssertionError(error);
    }

    private static void publish(PartyControls p, String[] fields) throws Exception {
        Files.writeString(p.folder.resolve("party.txt"), String.join("|", fields));
        p.readAt = 0;
        p.frame();
    }

    public static void main(String[] args) throws Exception {
        var fields = Files.readString(Path.of(args[0])).split("[|]", -1);
        var dir = Files.createTempDirectory("control-replay-");
        var p = new PartyControls(fake(Client.class, fake(Player.class, null)), dir);
        fields[2] = "1";
        token = 99; // Deliberately behind or unrelated to the latest selection.
        publish(p, fields);
        require(p.members.length == 3 && p.members[1].id() == 2 && p.members[2].id() == 3, "Expected trio");
        p.focus(1);
        require(p.waitFor > p.ack && !p.ready, "Pending switch");
        fields[1] = Long.toString(p.waitFor);
        fields[2] = "2";
        reads = 0;
        token = 1;
        publish(p, fields);
        require(reads > 0 && p.ack == p.waitFor && p.selected == 1 && !p.ready, "Accepted stale inventory");
        System.out.println("ControlTrace focus=2 acknowledged, token=1, input held");

        p.focus(2);
        require(p.waitFor > p.ack && p.selected == 2, "Pending switch to third survivor");
        p.input.add(() -> { throw new AssertionError("Stale queued input reached replacement row"); });
        // Survivor 2 dies before the acknowledgement. ID 3 moves from row 3 to row 2.
        for (int i : new int[]{6, 13}) {
            String[] rows = fields[i].split(";");
            require(rows.length == 3 && rows[1].startsWith("2,"), "Unexpected roster");
            fields[i] = String.join(";", rows[0], rows[2]);
        }
        fields[2] = "1";
        publish(p, fields);
        require(p.members.length == 2 && p.members[p.selected].id() == 3 && !p.ready && p.input.isEmpty(),
            "Lost intended ID during roster shrink");
        System.out.println("ControlTrace removed=2 intended=3 row=2 stale queue cleared");
        fields[1] = Long.toString(p.waitFor);
        fields[2] = "3";
        reads = 0;
        publish(p, fields);
        require(p.members[p.selected].id() == 3 && reads > 0 && !p.ready, "Wrong panel after death");
        System.out.println("ControlReplay PASS");
    }
}
