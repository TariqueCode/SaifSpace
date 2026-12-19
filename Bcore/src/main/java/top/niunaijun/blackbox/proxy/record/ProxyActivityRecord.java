package top.niunaijun.blackbox.proxy.record;

import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.IBinder;

import top.niunaijun.blackbox.utils.Slog;
import top.niunaijun.blackbox.utils.compat.BundleCompat;


public class ProxyActivityRecord {
    public static final String KEY_TARGET_TOKEN = "_B_|_target_token_";
    public static final String KEY_TARGET = "_B_|_target_";

    public int mUserId;
    public ActivityInfo mActivityInfo;
    public Intent mTarget;
    public IBinder mActivityRecord;

    public ProxyActivityRecord(int userId, ActivityInfo activityInfo, Intent target, IBinder activityRecord) {
        mUserId = userId;
        mActivityInfo = activityInfo;
        mTarget = target;
        mActivityRecord = activityRecord;
    }

    public static void saveStub(Intent shadow, Intent target, ActivityInfo activityInfo, IBinder activityRecord, int userId) {
        shadow.putExtra("_B_|_user_id_", userId);
        shadow.putExtra("_B_|_activity_info_", activityInfo);
        String token = PendingTargetIntents.stash(target);
        if (token != null) {
            shadow.putExtra(KEY_TARGET_TOKEN, token);
        } else {
            shadow.putExtra(KEY_TARGET, target);
        }
        BundleCompat.putBinder(shadow, "_B_|_activity_record_v_", activityRecord);
    }

    public static ProxyActivityRecord create(Intent intent) {
        int userId = intent.getIntExtra("_B_|_user_id_", 0);
        ActivityInfo activityInfo = intent.getParcelableExtra("_B_|_activity_info_");
        String token = intent.getStringExtra(KEY_TARGET_TOKEN);
        Intent target = PendingTargetIntents.retrieve(token);
        boolean stashHit = target != null;
        if (target == null) {
            target = intent.getParcelableExtra(KEY_TARGET);
        }
        Slog.d("ProxyActivityRecord", "create: token=" + token + " stashHit=" + stashHit
                + " target=" + (target == null ? null : target.getComponent()));
        IBinder activityRecord = BundleCompat.getBinder(intent, "_B_|_activity_record_v_");
        return new ProxyActivityRecord(userId, activityInfo, target, activityRecord);
    }
}
