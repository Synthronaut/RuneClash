import java.lang.reflect.Proxy;
import java.util.Arrays;
import net.runelite.api.*;
import net.runelite.api.coords.LocalPoint;

// Offline only. Mock the view bounds, use the installed API's real coordinate conversions.
class ClientProbe {
    static WorldView scene(int x, int y) {
        int bx = (x / 8 - 6) * 8, by = (y / 8 - 6) * 8;
        return (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(),
            new Class<?>[]{WorldView.class}, (p,m,a) -> switch (m.getName()) {
                case "getBaseX" -> bx;
                case "getBaseY" -> by;
                case "getSizeX", "getSizeY" -> 104;
                case "getId" -> -1;
                case "getPlane" -> 0;
                default -> throw new UnsupportedOperationException(m.getName());
            });
    }
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        System.out.println("PASS " + name);
    }
    public static void main(String[] args) throws Exception {
        System.out.println(Client.class.getProtectionDomain().getCodeSource().getLocation().getPath().replaceAll(".*/",""));
        for (String axis : new String[]{"X","Y","Z"})
            Client.class.getMethod("setCameraFocalPoint"+axis, double.class);
        Client.class.getMethod("setCameraMode", int.class);
        Client.class.getMethod("createRuneLiteObject");
        RuneLiteObject.class.getMethod("setLocation", LocalPoint.class, int.class);
        WorldView.class.getMethod("getSelectedSceneTile");
        System.out.println("Camera, tile selection and preview method signatures present");
        System.out.println("Skill entries excl. OVERALL: " + Arrays.stream(Skill.values()).filter(s -> !s.name().equals("OVERALL")).count());
        Class<?> zoom = Class.forName("net.runelite.client.plugins.camera.CameraConfig");
        int low = zoom.getField("OUTER_LIMIT_MIN").getInt(null);
        int high = zoom.getField("OUTER_LIMIT_MAX").getInt(null);
        check(zoom.getMethod("outerLimit").getReturnType()==int.class && high>low,
            "outer zoom adjustment present ("+low+" to "+high+")");
        Class.forName("net.runelite.client.input.KeyManager", false, ClientProbe.class.getClassLoader()).getMethod("registerKeyListener",
            Class.forName("net.runelite.client.input.KeyListener"));
        System.out.println("Keyboard listener registration available");
        var home = scene(3222,3218);
        var away = scene(3210,3424);
        check(LocalPoint.fromWorld(home,3222,3218)!=null,"home visible");
        check(LocalPoint.fromWorld(home,3210,3424)==null,"distant party outside home scene");
        check(LocalPoint.fromWorld(away,3210,3424)!=null,"party projects in separate view");
        check(LocalPoint.fromWorld(away,3222,3218)==null,"home outside party scene");
        int clipped=0;
        for(int x=home.getBaseX()+100;x<home.getBaseX()+110;x++)
            if(LocalPoint.fromWorld(home,x,3218)==null)clipped++;
        check(clipped==6,"six of ten proposed wall tiles cross scene edge");
    }
}


