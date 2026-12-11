package top.nkbe.niagram.helpers;

import android.text.TextUtils;

import com.google.gson.Gson;

import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_bots;

import java.util.HashMap;

public class CloudStorageHelper extends AccountInstance {

    private static final CloudStorageHelper[] Instance = new CloudStorageHelper[UserConfig.MAX_ACCOUNT_COUNT];
    private static final long WEBVIEW_BOT_ID = 1433866570L;
    private static final String WEBVIEW_BOT = "NextAloneBot";

    private final Gson gson = new Gson();

    public CloudStorageHelper(int num) {
        super(num);
    }

    public static CloudStorageHelper getInstance(int num) {
        CloudStorageHelper localInstance = Instance[num];
        if (localInstance == null) {
            synchronized (CloudStorageHelper.class) {
                localInstance = Instance[num];
                if (localInstance == null) {
                    Instance[num] = localInstance = new CloudStorageHelper(num);
                }
            }
        }
        return localInstance;
    }

    private void invokeWebViewCustomMethod(String method, String data, Utilities.Callback2<String, String> callback) {
        invokeWebViewCustomMethod(method, data, true, callback);
    }

    private void invokeWebViewCustomMethod(String method, String data, boolean searchUser, Utilities.Callback2<String, String> callback) {
        TLRPC.User user = getMessagesController().getUser(WEBVIEW_BOT_ID);
        if (user == null || user.min || user.access_hash == 0) {
            if (searchUser) {
                getUserHelper().resolveUser(WEBVIEW_BOT, WEBVIEW_BOT_ID, resolvedUser -> {
                    if (resolvedUser != null) {
                        invokeWebViewCustomMethod(method, data, false, callback);
                    } else if (callback != null) {
                        callback.run(null, "USER_NOT_FOUND");
                    }
                });
            } else if (callback != null) {
                callback.run(null, "USER_NOT_FOUND");
            }
            return;
        }
        TL_bots.invokeWebViewCustomMethod req = new TL_bots.invokeWebViewCustomMethod();
        req.bot = getMessagesController().getInputUser(user);
        req.custom_method = method;
        req.params = new TLRPC.TL_dataJSON();
        req.params.data = data;
        getConnectionsManager().sendRequest(req, (res, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (callback != null) {
                if (error != null) {
                    callback.run(null, error.text);
                } else if (res instanceof TLRPC.TL_dataJSON) {
                    callback.run(((TLRPC.TL_dataJSON) res).data, null);
                } else {
                    callback.run(null, null);
                }
            }
        }));
    }

    public void setItem(String key, String value, Utilities.Callback2<String, String> callback) {
        HashMap<String, String> map = new HashMap<>();
        map.put("key", key);
        map.put("value", value);
        invokeWebViewCustomMethod("saveStorageValue", gson.toJson(map), callback);
    }

    public void getItem(String key, Utilities.Callback2<String, String> callback) {
        getItems(new String[]{key}, (res, error) -> {
            if (callback == null) {
                return;
            }
            if (error == null) {
                callback.run(res != null ? res.get(key) : null, null);
            } else {
                callback.run(null, error);
            }
        });
    }

    public void getItems(String[] keys, Utilities.Callback2<HashMap<String, String>, String> callback) {
        HashMap<String, String[]> map = new HashMap<>();
        map.put("keys", keys);
        invokeWebViewCustomMethod("getStorageValues", gson.toJson(map), (res, error) -> {
            if (callback == null) {
                return;
            }
            if (error == null) {
                try {
                    //noinspection unchecked
                    HashMap<String, String> parsed = !TextUtils.isEmpty(res) ? gson.fromJson(res, HashMap.class) : null;
                    callback.run(parsed != null ? parsed : new HashMap<>(), null);
                } catch (Exception e) {
                    callback.run(null, e.getLocalizedMessage());
                }
            } else {
                callback.run(null, error);
            }
        });
    }

    public void removeItem(String key, Utilities.Callback2<String, String> callback) {
        removeItems(new String[]{key}, callback);
    }

    public void removeItems(String[] keys, Utilities.Callback2<String, String> callback) {
        HashMap<String, String[]> map = new HashMap<>();
        map.put("keys", keys);
        invokeWebViewCustomMethod("deleteStorageValues", gson.toJson(map), callback);
    }

    public void getKeys(Utilities.Callback2<String[], String> callback) {
        invokeWebViewCustomMethod("getStorageKeys", "{}", (res, error) -> {
            if (callback == null) {
                return;
            }
            if (error == null) {
                try {
                    String[] keys = !TextUtils.isEmpty(res) ? gson.fromJson(res, String[].class) : null;
                    callback.run(keys != null ? keys : new String[0], null);
                } catch (Exception e) {
                    callback.run(null, e.getLocalizedMessage());
                }
            } else {
                callback.run(null, error);
            }
        });
    }
}
