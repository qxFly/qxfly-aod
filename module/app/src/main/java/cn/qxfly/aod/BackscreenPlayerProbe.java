package cn.qxfly.aod;

import android.content.Context;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * 背屏进程自己的「当前播放器」探测。
 *
 * <p>为什么需要它：背屏进程要靠播放器包名才能调
 * {@code SmartAssistantManager#g(pkg, bundle)} 建音乐卡。之前这个包名只由 App
 * 进程（SystemUI）推过来，一旦那条链路拿不到 Context 或 MediaSession 就整条断掉，
 * 背屏这边 {@code show()} 只能静默返回 → 卡片永远不出现。
 *
 * <p>背屏进程本身持有 {@code MEDIA_CONTENT_CONTROL}（系统应用），可以直接用
 * {@link MediaSessionManager#getActiveSessions} 列出会话，挑「正在播放」的那个。
 * 结果写回 provider 的 {@code lyricPackage}，同时给 {@link BackscreenCardAuto} 用。
 */
final class BackscreenPlayerProbe {

    /** 两次探测之间至少间隔，避免每 600ms 查一次 binder。 */
    private static final long PROBE_GAP_MS = 4000L;

    private final MediaSessionManager mSessions;
    @NonNull
    private final ModuleReporter mReporter;

    private volatile long mLastProbeAt;
    @Nullable
    private volatile String mPackage;
    @Nullable
    private volatile String mTitle;
    @Nullable
    private volatile String mArtist;
    private volatile boolean mWarned;

    BackscreenPlayerProbe(@NonNull Context context, @NonNull ModuleReporter reporter) {
        MediaSessionManager sessions = (MediaSessionManager)
                context.getSystemService(Context.MEDIA_SESSION_SERVICE);
        mSessions = sessions;
        mReporter = reporter;
    }

    /** 正在播放的包名（没有则 null）。 */
    @Nullable
    String packageName() {
        return mPackage;
    }

    @Nullable
    String title() {
        return mTitle;
    }

    @Nullable
    String artist() {
        return mArtist;
    }

    /**
     * 刷新一次（节流）。发现换了播放器时把包名推回 provider。
     * 可以任意线程调用；内部的 MediaController 调用都是同步 binder。
     */
    void refresh() {
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - mLastProbeAt < PROBE_GAP_MS) {
            return;
        }
        mLastProbeAt = now;
        MediaSessionManager sessions = mSessions;
        if (sessions == null) {
            return;
        }
        try {
            List<MediaController> active = sessions.getActiveSessions(null);
            MediaController best = pick(active);
            if (best == null) {
                return;
            }
            String pkg = best.getPackageName();
            if (pkg == null || pkg.isEmpty()) {
                return;
            }
            boolean changed = !pkg.equals(mPackage);
            mPackage = pkg;
            try {
                android.media.MediaMetadata md = best.getMetadata();
                if (md != null) {
                    mTitle = md.getString(android.media.MediaMetadata.METADATA_KEY_TITLE);
                    mArtist = md.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST);
                }
            } catch (Throwable ignored) {
                // 元数据只是辅助信息。
            }
            if (changed) {
                AodLog.i("backscreen player probe: " + pkg);
                mReporter.reportPlayerPackage(pkg);
            }
        } catch (Throwable t) {
            if (!mWarned) {
                mWarned = true;
                AodLog.w("backscreen player probe unavailable: "
                        + t.getClass().getSimpleName() + ": " + t.getMessage());
            }
        }
    }

    /** 挑一个正在播放的会话；都没有时返回 null（不猜暂停中的会话）。 */
    @Nullable
    private static MediaController pick(@Nullable List<MediaController> sessions) {
        if (sessions == null) {
            return null;
        }
        MediaController paused = null;
        for (MediaController controller : sessions) {
            PlaybackState st;
            try {
                st = controller.getPlaybackState();
            } catch (Throwable t) {
                continue;
            }
            if (st == null) {
                continue;
            }
            int state = st.getState();
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                return controller;
            }
            if (paused == null && (state == PlaybackState.STATE_PAUSED
                    || state == PlaybackState.STATE_FAST_FORWARDING
                    || state == PlaybackState.STATE_REWINDING)) {
                paused = controller;
            }
        }
        return paused;
    }

    /** 包名是否属于我们（日志用）。 */
    static boolean samePackage(@Nullable String a, @Nullable String b) {
        return a != null && b != null
                && a.toLowerCase(Locale.ROOT).equals(b.toLowerCase(Locale.ROOT));
    }
}
