package ca.algonquin.courtside;

import javafx.application.Platform;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Shares one JavaFX toolkit across UI tests in the test JVM. */
final class FxTestSupport {
    private static boolean started;

    static synchronized void run(Callable<Void> work) throws Exception {
        if (!started) {
            try {
                Platform.startup(() -> Platform.setImplicitExit(false));
            } catch (IllegalStateException alreadyRunning) {
                // Another test class (for example BackgroundTest) already started JavaFX.
                Platform.setImplicitExit(false);
            }
            started = true;
        }
        FutureTask<Void> check = new FutureTask<>(work);
        Platform.runLater(check);
        check.get(20, TimeUnit.SECONDS);
    }
}
