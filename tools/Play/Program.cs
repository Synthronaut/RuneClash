using System.Diagnostics;

internal static class Program
{
    static readonly string Home=Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
    static readonly string Engine=Path.Combine(Home,@"Tools\Godot\Godot_v4.8-stable_mono_win64\Godot_v4.8-stable_mono_win64.exe");
    static readonly string Root=Path.GetFullPath(Path.Combine(AppContext.BaseDirectory,"..",".."));
    static readonly string Game=Path.Combine(Root,"game");
    static readonly string Art=Path.Combine(Game,"assets","preview");
    static readonly string Stage=Path.Combine(Root,"cachelab","stage");
    static readonly string Log=Path.Combine(Root,"cachelab","last-import.log");
    static async Task Run(string executable,params string[] args){
        var start=new ProcessStartInfo(executable){UseShellExecute=false,CreateNoWindow=true,WorkingDirectory=Root,RedirectStandardOutput=true,RedirectStandardError=true};
        foreach(var arg in args)start.ArgumentList.Add(arg);
        start.Environment["RUNECLASH_STAGE"]="1";
        using var process=Process.Start(start)!;
        var stdout=process.StandardOutput.ReadToEndAsync();
        var stderr=process.StandardError.ReadToEndAsync();
        await process.WaitForExitAsync();
        await File.AppendAllTextAsync(Log,await stdout+await stderr);
        if(process.ExitCode!=0)throw new Exception("Import did not complete.");
    }
    static async Task Update(string zip,int expected){
        File.WriteAllText(Log,"");
        await Run("node.exe","cachelab/export-match.mjs",zip);
        string marker=Path.Combine(Stage,"version.txt");
        if(File.ReadAllText(marker).Trim()!=expected.ToString())throw new Exception("Unexpected archive revision.");
        var files=Directory.GetFiles(Stage).Where(f=>f!=marker).ToList();
        string backup=Path.Combine(Root,"cachelab","prior");
        Directory.CreateDirectory(backup);
        foreach(var f in files){
            var dst=Path.Combine(Art,Path.GetFileName(f));
            if(File.Exists(dst))File.Copy(dst,Path.Combine(backup,Path.GetFileName(f)),true);
        }
        try{
            foreach(var f in files)File.Copy(f,Path.Combine(Art,Path.GetFileName(f)),true);
            await Run(Engine,"--headless","--path",Game,"--import");
            File.Copy(marker,Path.Combine(Art,"version.txt"),true);
        }catch{
            foreach(var f in Directory.GetFiles(backup))File.Copy(f,Path.Combine(Art,Path.GetFileName(f)),true);
            await Run(Engine,"--headless","--path",Game,"--import");
            throw;
        }
    }
    [STAThread]
    static int Main(string[] args){
        ApplicationConfiguration.Initialize();
        try{
            using var guard=new Mutex(true,"RuneClashLocalImport",out bool first);
            if(!first)return 1;
            bool test=args.Length==2&&args[0]=="--check-import";
            var downloads=Path.Combine(Home,"Downloads");
            string? zip=test?args[1]:args.Length==1&&args[0].EndsWith(".zip",StringComparison.OrdinalIgnoreCase)?args[0]:
                Directory.Exists(downloads)?Directory.EnumerateFiles(downloads,"cache-oldschool-live-en-b243-*openrs2#2796*.zip").FirstOrDefault():null;
            if(zip!=null&&(test||File.ReadAllText(Path.Combine(Art,"version.txt")).Trim()!="243")){
                Exception? issue=null;
                if(test){Update(zip,241).GetAwaiter().GetResult();return 0;}
                using var form=new Form{Text="RuneClash",StartPosition=FormStartPosition.CenterScreen,ClientSize=new System.Drawing.Size(390,94),ControlBox=false,FormBorderStyle=FormBorderStyle.FixedDialog};
                form.Controls.Add(new Label{Text="Preparing your Old School cache for RuneClash...",AutoSize=true,Left=18,Top=18});
                form.Controls.Add(new ProgressBar{Style=ProgressBarStyle.Marquee,Left=18,Top=51,Width=350});
                form.Shown+=async(_,_)=>{
                    try{await Update(zip,243);}catch(Exception ex){issue=ex;}
                    form.Close();
                };
                Application.Run(form);
                if(issue!=null)MessageBox.Show("Could not import #2796. RuneClash will open the previous build. "+issue.Message,"RuneClash");
            }
            var info=new ProcessStartInfo(Engine){UseShellExecute=false,WorkingDirectory=Game};
            foreach(var a in new[]{"--path",Game,"--rendering-method","gl_compatibility","--scene","res://scenes/Settlement.tscn"})info.ArgumentList.Add(a);
            Process.Start(info);
            return 0;
        }catch(Exception error){
            File.AppendAllText(Log,error.ToString());
            if(!args.Contains("--check-import"))MessageBox.Show(error.Message,"RuneClash");
            return 1;
        }
    }
}
