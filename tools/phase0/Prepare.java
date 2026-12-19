import java.nio.file.Path;

// Reuse the release launcher's ephemeral guest identity for this test directory.
class Prepare {
    public static void main(String[] args) throws Exception {
        Path base = Path.of("").toAbsolutePath();
        Play.prepare(base, base.resolve("profile"));
    }
}
