package app.batchrenamer;

import android.app.Application;

public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        DebugLog.init(this);
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            DebugLog.crash("Uncaught exception in thread \"" + t.getName() + "\"", e);
            DebugLog.close();
            if (previous != null) previous.uncaughtException(t, e);
        });
    }
}
