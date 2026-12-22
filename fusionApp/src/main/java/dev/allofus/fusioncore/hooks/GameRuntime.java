package dev.allofus.fusioncore.hooks;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PersistableBundle;
import android.os.UserHandle;
import android.util.Log;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import java.io.File;
import java.util.ArrayList;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import dalvik.system.PathClassLoader;
import dev.allofus.fusioncore.tools.NativeLibraryManager;
import dev.allofus.fusioncore.R;
import dev.allofus.fusioncore.tools.CustomContextWrapper;

public final class GameRuntime {
    private static android.app.Application gameApplication;
    private GameRuntime() {}

    public static android.app.Application getGameApplication() { return gameApplication; }

    // CriCri Mods: true while a game activity exists in this process (the "Jogar com mods" icon then just brings
    // the game back instead of starting a second one).
    private static volatile int jogoAtividades;
    public static boolean jogoAberto() { return jogoAtividades > 0; }

    /** The task the game is in, and whether the app's home screen was opened on top of it (the phone's app icon, with the game open). */
    private static volatile int tarefaDoJogo = -1;
    public static volatile boolean inicioPorCima;

    /**
     * (22/12, visto no Redmi) Back to the running game from {@code de}, which then finishes. The launcher intent only does it when the app
     * was opened by its icon: with the game opened by a link (the live queue's case), Android put a new home screen on top of the game.
     */
    public static void voltarAoJogo(Activity de) {
        try {
            if (inicioPorCima) {
                de.startActivity(new Intent(de, dev.allofus.fusioncore.StubActivity.class));   // singleTask: comes back alone in front
            } else if (tarefaDoJogo != -1 && de.getTaskId() != tarefaDoJogo) {
                for (android.app.ActivityManager.AppTask t : de.getSystemService(android.app.ActivityManager.class).getAppTasks()) {
                    if (t.getTaskInfo().id == tarefaDoJogo) t.moveToFront();
                }
            }   // same task: the game is right behind this screen
        } catch (RuntimeException e) {
            Log.w("GameRuntime", "voltar ao jogo: " + e.getClass().getSimpleName());
        }
        de.finish();
    }

    /**
     * (22/12) The links stay in "recent apps" now (AndroidManifest). Tapping that card after the game closed sends the same link again, hours
     * later: it only opens the app then, and never enters a queue or opens a replay by itself. True = already handled, and {@code de} finished.
     */
    public static boolean voltouDosRecentes(Activity de) {
        Intent link = de.getIntent();
        if (link == null || (link.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) return false;
        if (jogoAberto()) {
            voltarAoJogo(de);
        } else {
            de.startActivity(new Intent(de, dev.allofus.fusioncore.SelectorActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            de.finish();
        }
        return true;
    }

    public static void initializeApplication(Context gameContext, Context fusionContext)
            throws ReflectiveOperationException {
        String className = gameContext.getApplicationInfo().className;
        if (gameApplication != null || className == null) return;
        android.app.Application application = (android.app.Application) gameContext.getClassLoader()
                .loadClass(className).getDeclaredConstructor().newInstance();
        Method attach = android.app.Application.class.getDeclaredMethod("attach", Context.class);
        attach.setAccessible(true);
        attach.invoke(application, new CustomContextWrapper(gameContext, fusionContext, application));
        gameApplication = application;
        application.onCreate();
        Log.i("GameRuntime", "Initialized application " + className);
    }

    public static Context prepareGameContext(Context gameContext, ClassLoader fusionLoader)
            throws ReflectiveOperationException {
        android.content.pm.ApplicationInfo info = gameContext.getApplicationInfo();
        ArrayList<String> apks = new ArrayList<>();
        apks.add(info.sourceDir);
        if (info.splitSourceDirs != null) Collections.addAll(apks, info.splitSourceDirs);
        ClassLoader gameLoader = new GameClassLoader(String.join(File.pathSeparator, apks),
                info.nativeLibraryDir, fusionLoader);
        return new ContextWrapper(gameContext) {
            @Override public ClassLoader getClassLoader() { return gameLoader; }
        };
    }

    private static final class GameClassLoader extends PathClassLoader {
        GameClassLoader(String dexPath, String libraryPath, ClassLoader parent) {
            super(dexPath, libraryPath, parent);
        }

        @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (this) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    boolean platform = name.startsWith("java.") || name.startsWith("javax.") ||
                            name.startsWith("android.") || name.startsWith("dalvik.") ||
                            name.startsWith("sun.") || name.startsWith("org.w3c.") ||
                            name.startsWith("org.xml.") || name.startsWith("dev.allofus.fusioncore.");
                    if (!platform) {
                        try { loaded = findClass(name); }
                        catch (ClassNotFoundException ignored) { }
                    }
                    if (loaded == null) loaded = super.loadClass(name, false);
                }
                if (resolve) resolveClass(loaded);
                return loaded;
            }
        }

        @Override public String findLibrary(String name) {
            String override = NativeLibraryManager.findLibrary(name);
            return override != null ? override : super.findLibrary(name);
        }
    }

    public static void install(Context gameContext) throws ReflectiveOperationException {
        Class<?> threadClass = Class.forName("android.app.ActivityThread");
        Method currentThread = threadClass.getDeclaredMethod("currentActivityThread");
        currentThread.setAccessible(true);
        Object thread = currentThread.invoke(null);
        Field instrumentation = threadClass.getDeclaredField("mInstrumentation");
        instrumentation.setAccessible(true);
        Instrumentation original = (Instrumentation) instrumentation.get(thread);
        if (!(original instanceof GameInstrumentation)) {
            instrumentation.set(thread, new GameInstrumentation(original, gameContext));
        }
        Log.i("GameRuntime", "Installed activity loading");
    }

    private static final class GameInstrumentation extends Instrumentation {
        private final Instrumentation original;
        private final Context gameContext;
        private final Map<Activity, Intent> pendingIntents = Collections.synchronizedMap(new WeakHashMap<>());
        private final java.util.Set<Activity> gameActivities = Collections.newSetFromMap(new WeakHashMap<>());

        GameInstrumentation(Instrumentation original, Context gameContext) {
            this.original = original;
            this.gameContext = gameContext;
        }

        @Override public Activity newActivity(ClassLoader loader, String name, Intent intent)
                throws InstantiationException, IllegalAccessException, ClassNotFoundException {
            intent.setExtrasClassLoader(gameContext.getClassLoader());
            if (!InstrumentationHooks.isDynamicIntent(intent)) return original.newActivity(loader, name, intent);
            Intent target = InstrumentationHooks.resolveOriginalIntent(intent);
            if (target == null || target.getComponent() == null) {
                throw new InstantiationException("Missing dynamic activity intent");
            }
            target = new Intent(target);
            target.setExtrasClassLoader(gameContext.getClassLoader());
            if (intent.hasExtra(InstrumentationHooks.EXTRA_FUSION_CONFIG)) {
                target.putExtra(InstrumentationHooks.EXTRA_FUSION_CONFIG,
                        intent.<android.os.Parcelable>getParcelableExtra(InstrumentationHooks.EXTRA_FUSION_CONFIG));
            }
            if (intent.hasExtra(InstrumentationHooks.EXTRA_TARGET_ORIENTATION)) {
                target.putExtra(InstrumentationHooks.EXTRA_TARGET_ORIENTATION,
                        intent.getIntExtra(InstrumentationHooks.EXTRA_TARGET_ORIENTATION,
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED));
            }
            Activity activity = original.newActivity(gameContext.getClassLoader(),
                    target.getComponent().getClassName(), target);
            pendingIntents.put(activity, target);
            gameActivities.add(activity);
            jogoAtividades = gameActivities.size();
            return activity;
        }

        private void prepare(Activity activity) {
            Intent target = pendingIntents.remove(activity);
            if (target == null) return;
            try {
                activity.setIntent(target);
                Context fusionBase = activity.getBaseContext();
                // CriCri Mods (06/12): a game session started (when to ask for a rating counts sessions; nothing else is kept)
                try { dev.allofus.fusioncore.tools.PedidoDeAvaliacao.jogoAbriu(fusionBase); } catch (RuntimeException ignored) { }
                Field base = ContextWrapper.class.getDeclaredField("mBase");
                base.setAccessible(true);
                base.set(activity, new CustomContextWrapper(gameContext, fusionBase));
                if (gameApplication != null) {
                    Field application = Activity.class.getDeclaredField("mApplication");
                    application.setAccessible(true);
                    application.set(activity, gameApplication);
                }
                Field resources = ContextThemeWrapper.class.getDeclaredField("mResources");
                resources.setAccessible(true);
                resources.set(activity, null);
                ActivityInfo info = gameContext.getPackageManager().getActivityInfo(
                        new android.content.ComponentName(gameContext.getPackageName(), activity.getClass().getName()), 0);
                android.content.res.Resources.Theme theme = activity.getResources().newTheme();
                theme.applyStyle(info.getThemeResource() != 0 ? info.getThemeResource()
                        : android.R.style.Theme_Black_NoTitleBar, true);
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    activity.setTheme(theme);
                } else {
                    Field oldTheme = ContextThemeWrapper.class.getDeclaredField("mTheme");
                    oldTheme.setAccessible(true);
                    oldTheme.set(activity, theme);
                }
                InstrumentationHooks.applyTargetOrientation(activity);
                if (target.hasExtra(InstrumentationHooks.EXTRA_FUSION_CONFIG)) {
                    ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
                    Context loadingTheme = new ContextThemeWrapper(fusionBase, androidx.appcompat.R.style.Theme_AppCompat);
                    android.view.View espera = LayoutInflater.from(loadingTheme).inflate(R.layout.loading_view, decor, false);
                    decor.addView(espera);
                    dev.allofus.fusioncore.tools.TelaDaEntrada.vestir(espera);
                }
            } catch (Exception e) {
                throw new IllegalStateException("Cannot prepare activity", e);
            }
        }

        @Override public void callActivityOnCreate(Activity activity, Bundle state) {
            prepare(activity);
            original.callActivityOnCreate(activity, state);
        }
        @Override public void callActivityOnCreate(Activity activity, Bundle state, PersistableBundle persistentState) {
            prepare(activity);
            original.callActivityOnCreate(activity, state, persistentState);
        }
        @Override public void callActivityOnResume(Activity activity) {
            if (gameActivities.contains(activity)) {
                tarefaDoJogo = activity.getTaskId();
                InstrumentationHooks.applyTargetOrientation(activity);
                // CriCri Mods: the screen refresh rate that matches the frame rate picked in the game's "Mods" tab.
                dev.allofus.fusioncore.tools.Otimizacoes.pedirTaxaDaTela(activity);
            }
            original.callActivityOnResume(activity);
        }
        @Override public void callActivityOnPause(Activity activity) {
            if (gameActivities.contains(activity)) {
                try { dev.allofus.fusioncore.tools.PedidoDeAvaliacao.jogoPausou(); } catch (RuntimeException ignored) { }
            }
            original.callActivityOnPause(activity);
        }
        @Override public void callActivityOnNewIntent(Activity activity, Intent intent) {
            Intent target = InstrumentationHooks.resolveOriginalIntent(intent);
            original.callActivityOnNewIntent(activity, target != null ? target : intent);
        }
        @Override public void callActivityOnDestroy(Activity activity) {
            pendingIntents.remove(activity);
            gameActivities.remove(activity);
            jogoAtividades = gameActivities.size();
            original.callActivityOnDestroy(activity);
        }
        @Override public boolean onException(Object object, Throwable error) {
            return original.onException(object, error);
        }

        private Intent wrap(Intent intent) {
            if (intent == null || intent.getComponent() == null || InstrumentationHooks.isDynamicIntent(intent)) return intent;
            String packageName = intent.getComponent().getPackageName();
            String className = intent.getComponent().getClassName();
            if (!packageName.equals(gameContext.getPackageName()) &&
                    !packageName.equals(dev.allofus.fusioncore.BuildConfig.APPLICATION_ID)) return intent;
            if (className.startsWith("dev.allofus.fusioncore.")) return intent;
            Intent wrapped = InstrumentationHooks.getInjectedIntent(intent);
            wrapped.setComponent(new android.content.ComponentName(
                    dev.allofus.fusioncore.BuildConfig.APPLICATION_ID,
                    dev.allofus.fusioncore.SecondaryStubActivity.class.getName()));
            return wrapped;
        }

        private ActivityResult start(Class<?> targetType, Context who, IBinder contextThread,
                                     IBinder token, Object target, Intent intent, int requestCode,
                                     Bundle options, UserHandle user) {
            try {
                Class<?>[] types = user == null
                        ? new Class<?>[] {Context.class, IBinder.class, IBinder.class, targetType, Intent.class, int.class, Bundle.class}
                        : new Class<?>[] {Context.class, IBinder.class, IBinder.class, targetType, Intent.class, int.class, Bundle.class, UserHandle.class};
                Method method = Instrumentation.class.getDeclaredMethod("execStartActivity", types);
                method.setAccessible(true);
                Object[] args = user == null
                        ? new Object[] {who, contextThread, token, target, wrap(intent), requestCode, options}
                        : new Object[] {who, contextThread, token, target, wrap(intent), requestCode, options, user};
                return (ActivityResult) method.invoke(original, args);
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause();
                if (cause instanceof RuntimeException) throw (RuntimeException) cause;
                if (cause instanceof Error) throw (Error) cause;
                throw new IllegalStateException("Cannot launch activity", cause);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot dispatch activity", e);
            }
        }

        public ActivityResult execStartActivity(Context who, IBinder thread, IBinder token,
                                               Activity target, Intent intent, int code, Bundle options) {
            return start(Activity.class, who, thread, token, target, intent, code, options, null);
        }
        public ActivityResult execStartActivity(Context who, IBinder thread, IBinder token,
                                               String target, Intent intent, int code, Bundle options) {
            return start(String.class, who, thread, token, target, intent, code, options, null);
        }
        public ActivityResult execStartActivity(Context who, IBinder thread, IBinder token,
                                               Activity target, Intent intent, int code, Bundle options, UserHandle user) {
            return start(Activity.class, who, thread, token, target, intent, code, options, user);
        }
    }
}