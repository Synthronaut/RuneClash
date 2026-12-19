import java.io.IOException;
import java.nio.file.*;
import java.util.concurrent.atomic.*;

/** Separate diagnostic for ColonyParty.publish and PartyControls.read on Windows. */
class StatusProbe {
    public static void main(String[] args) throws Exception {
        Path folder = Files.createTempDirectory("status-probe-");
        Path file = folder.resolve("party.txt"), temp = folder.resolve("party.tmp");
        String data = "A".repeat(1350);
        Files.writeString(file, data);
        try {
            for (boolean concurrent : new boolean[]{false, true, false}) {
                var stop = new AtomicBoolean();
                var reads = new AtomicInteger();
                var badReads = new AtomicInteger();
                Thread reader = new Thread(() -> {
                    while (!stop.get()) {
                        try {
                            if (!data.equals(Files.readString(file))) badReads.incrementAndGet();
                        } catch (IOException e) {
                            badReads.incrementAndGet();
                        }
                        reads.incrementAndGet();
                    }
                });
                int failures = 0;
                if (concurrent) reader.start();
                try {
                    for (int i = 0; i < 1000; i++) {
                        Files.writeString(temp, data);
                        try {
                            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                        } catch (IOException e) {
                            if (++failures == 1) System.out.println("First move failure " + e.getClass().getName());
                        }
                    }
                } finally {
                    stop.set(true);
                    if (concurrent) reader.join();
                }
                System.out.printf("Concurrent=%s failures=%d/1000 reads=%d badReads=%d%n",
                    concurrent, failures, reads.get(), badReads.get());
            }
        } finally {
            Files.deleteIfExists(temp);
            Files.deleteIfExists(file);
            Files.delete(folder);
        }
    }
}
