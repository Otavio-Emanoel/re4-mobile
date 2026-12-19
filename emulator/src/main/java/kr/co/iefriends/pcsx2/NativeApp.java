package kr.co.iefriends.pcsx2;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.util.Log;
import android.view.Surface;

import com.armsx2.BiosInfo;

import java.io.File;
import java.lang.ref.WeakReference;

/**
 * Exact JNI bridge matching ARMSX2 3.0.4 (libemucore.so, GPL-3.0).
 * Keeps package/class/method names identical to upstream ARMSX2 native-lib.cpp
 * so the unmodified native core loads and binds cleanly.
 */
public class NativeApp {
    private static final String TAG = "RE4NativeApp";

    public static boolean hasNoNativeBinary = false;
    public static String loadErrorMessage = null;

    static {
        try {
            System.loadLibrary("emucore");
            hasNoNativeBinary = false;
            Log.i(TAG, "PCSX2_LOAD emucore OK");
        } catch (UnsatisfiedLinkError e) {
            hasNoNativeBinary = true;
            loadErrorMessage = e.getMessage();
            Log.e(TAG, "PCSX2_LOAD_FAILED emucore: " + e.getMessage());
        }
    }

    public interface PausedListener {
        void onVmPausedChanged(boolean paused);
    }

    private static WeakReference<Context> sContext;
    private static volatile PausedListener sPausedListener;
    public static volatile boolean sRumbleEnabled = true;

    public static void setPausedListener(PausedListener listener) {
        sPausedListener = listener;
    }

    public static Context getContext() {
        return sContext != null ? sContext.get() : null;
    }

    public static void initializeOnce(Context context, String dataRoot, String biosFolder) {
        sContext = new WeakReference<>(context.getApplicationContext());
        if (hasNoNativeBinary) {
            throw new IllegalStateException("Native core libemucore.so failed to load: " + loadErrorMessage);
        }
        initialize(dataRoot, biosFolder, Build.VERSION.SDK_INT);
    }

    // --- Core lifecycle ---
    public static native void initialize(String path, String biosFolder, int apiVer);
    public static native void onNativeSurfaceCreated();
    public static native void onNativeSurfaceChanged(Surface surface, int w, int h);
    public static native void onNativeSurfaceDestroyed();
    public static native void setDisplayRefreshRate(float hz);
    public static native boolean runVMThread(String path);
    public static native void pause();
    public static native void resume();
    public static native void setOutputPauseSuppressed(boolean suppressed);
    public static native void setAppBackgrounded(boolean backgrounded);
    public static native void shutdown();
    public static native boolean hasActiveVM();
    public static native int getPresentedFrameCount();
    public static native void setFreeSoftwareNotice(boolean show);

    // --- Settings ---
    public static native void setSetting(String section, String key, String type, String value);
    public static native void commitSettings();
    public static native void setAdpfEnabled(boolean enabled);
    public static native void setAspectRatio(int type);
    public static native void setFmvAspectRatio(int type);
    public static native void speedhackLimitermode(int value);
    public static native void setNominalSpeed(int percent);
    public static native void setFpsCap(int fps);
    public static native void setFrameSkip(int skip);
    public static native void setAudioVolume(int volume);
    public static native void setAudioMuted(boolean muted);
    public static native void setAudioSwapChannels(boolean swap);
    public static native void speedhackEecyclerate(int value);
    public static native void speedhackEecycleskip(int value);
    public static native void setInstantVU1(boolean enabled);
    public static native void renderUpscalemultiplier(float value);
    public static native void renderMipmap(int value);
    public static native void renderHalfpixeloffset(int value);
    public static native void renderTvShader(int value);
    public static native void renderSoftware();
    public static native void renderOpenGL();
    public static native void renderVulkan();
    public static native void renderAuto();
    public static native boolean isHardwareRenderer();
    public static native void flushShaderCache();
    public static native int reloadPatches();
    public static native void setEnableCheats(boolean enable);

    // --- Input ---
    public static native void setPadVibration(boolean isonoff);
    public static native void setPadButton(int index, int range, boolean iskeypressed);
    public static native void setPadButtonForPort(int port, int index, int range, boolean iskeypressed);
    public static native void resetKeyStatus();

    // --- Game / BIOS metadata ---
    public static native String getGameTitle(String path);
    public static native String getGameSerial();
    public static native String getGameCRC();
    public static native String getPauseGameTitle();
    public static native String getPauseGameSerial();
    public static native BiosInfo getBiosInfoFromFd(int fd);
    public static native boolean isPs1BiosFromFd(int fd);
    public static native String getGameSerialFromFd(int fd);
    public static native int getCompatibilityForSerial(String serial);
    public static native String getRegionForSerial(String serial);
    public static native String getTitlesForSerial(String serial);

    // --- Memory cards & Save states ---
    public static native boolean createMemoryCard(String name, int type, int fileType);
    public static native boolean isMemoryCard(String name);
    public static native boolean isMemcardBusy();
    public static native boolean saveStateToSlot(int slot);
    public static native boolean loadStateFromSlot(int slot);
    public static native boolean saveStateToPath(String path);
    public static native int loadStateFromFile(String path);
    public static native String getLastStateLoadError();
    public static native String getGamePathSlot(int slot);
    public static native byte[] getImageSlot(int slot);
    public static native byte[] getSaveStateImage(String path);
    public static native boolean saveAutosaveState(int keep);
    public static native boolean loadAutosaveState();
    public static native boolean hasAutosaveState();
    public static native byte[] getAutosaveImage();
    public static native String getAutosaveGamePath();

    // --- Performance & telemetry ---
    public static native float getFPS();
    public static native float getInternalFPS();
    public static native float getNominalFrameRate();
    public static native float getVPS();
    public static native float getEmuSpeedPercent();
    public static native float getCpuThreadUsage();
    public static native float getGsThreadUsage();
    public static native float getGpuUsage();
    public static native float getAverageFrameTime();
    public static native void setThermals(float cpu, float gpu, float battery, boolean show);
    public static native String getPerfSnapshot();
    public static native String getPowerSnapshot();
    public static native String getBuildVersion();
    public static native String getCustomDriverStatus();
    public static native void emulog(String msg);
    public static native boolean isEmulogOpen();
    public static native void saveScreenshot(String pngPath);

    // --- Callbacks cached by native-lib.cpp during initialize() ---

    public static void vmSetPaused(boolean paused) {
        new Handler(Looper.getMainLooper()).post(() -> {
            PausedListener listener = sPausedListener;
            if (listener != null) {
                listener.onVmPausedChanged(paused);
            }
        });
    }

    public static void onPadRumble(int pad, int largeMotor, int smallMotor) {
        if (!sRumbleEnabled || pad != 0) return;
        try {
            Context ctx = getContext();
            if (ctx == null) return;
            int intensity = Math.max(largeMotor, smallMotor);
            Vibrator vibrator;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vm = (VibratorManager) ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                vibrator = vm != null ? vm.getDefaultVibrator() : null;
            } else {
                vibrator = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            }
            if (vibrator == null || !vibrator.hasVibrator()) return;
            if (intensity <= 12) {
                vibrator.cancel();
            } else {
                int amp = Math.max(1, Math.min(255, intensity));
                vibrator.vibrate(VibrationEffect.createOneShot(80L, amp));
            }
        } catch (Throwable ignored) {
            // Never allow an exception to escape back into native IOP thread.
        }
    }

    public static void playSound(String path) {
        // Not used (no RetroAchievements integration in standalone RE4 app).
    }

    public static void onAutoTuneCommitted(String serial, String section, String key, String value) {
        Log.d(TAG, "autoTuneCommitted: " + serial + " " + section + "/" + key + "=" + value);
    }

    public static void onAutoTuneDisplayScale(int value) {
        Log.d(TAG, "autoTuneDisplayScale: " + value);
    }

    public static void onEyeToyCameraWanted() {
        // Not used for Resident Evil 4.
    }

    public static String[] findSiblingChds(String uriString) {
        return new String[0];
    }

    public static int openContentUri(String uriString) {
        Context ctx = getContext();
        if (ctx == null || uriString == null || uriString.isEmpty()) return -1;
        try {
            ContentResolver cr = ctx.getContentResolver();
            ParcelFileDescriptor pfd = cr.openFileDescriptor(Uri.parse(uriString), "r");
            if (pfd != null) {
                return pfd.detachFd();
            }
        } catch (Throwable t) {
            Log.w(TAG, "openContentUri failed: " + uriString, t);
        }
        return -1;
    }

    public static boolean createDirectoryPath(String path) {
        if (path == null || path.isEmpty()) return false;
        try {
            File dir = new File(path);
            if (dir.isDirectory()) return true;
            dir.mkdirs();
            return dir.isDirectory();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean createFilePath(String path) {
        if (path == null || path.isEmpty()) return false;
        try {
            File file = new File(path);
            if (file.isFile()) return true;
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory()) parent.mkdirs();
            return file.createNewFile() || file.isFile();
        } catch (Throwable t) {
            return false;
        }
    }
}
