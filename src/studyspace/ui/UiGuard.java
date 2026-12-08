package studyspace.ui;

import studyspace.ui.port.AuthService.LoginResult;
import studyspace.ui.port.WaitlistService.ActionResult;
import studyspace.ui.port.WaitlistService.NotificationView;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 組員 E：服務介面的錯誤防護層。
 *
 * <p>後端（Controller / SQLite）丟出的非預期例外不會讓畫面當掉：
 * 操作類方法回傳失敗的 {@link ActionResult}／{@link LoginResult}；查詢類方法回傳空資料，
 * 並顯示一次友善的錯誤訊息（短時間內不重複跳出）。正常的業務規則失敗仍由後端以 ActionResult 回傳。
 */
public final class UiGuard {

    private static final String MESSAGE = "系統暫時無法完成此操作，請稍後再試。";
    private static final long DIALOG_INTERVAL_MS = 3000;
    private static final AtomicLong lastDialog = new AtomicLong();

    private UiGuard() { }

    @SuppressWarnings("unchecked")
    public static <T> T wrap(Class<T> type, T target) {
        if (target == null || (Proxy.isProxyClass(target.getClass())
                && Proxy.getInvocationHandler(target) instanceof Guard)) {
            return target; // 已經包過
        }
        // 代理同時實作目標物件的所有介面（例如 DEMO 的 DemoControls），讓 instanceof 判斷仍然有效
        java.util.Set<Class<?>> types = new java.util.LinkedHashSet<>();
        types.add(type);
        for (Class<?> k = target.getClass(); k != null; k = k.getSuperclass()) {
            types.addAll(java.util.Arrays.asList(k.getInterfaces()));
        }
        return (T) Proxy.newProxyInstance(type.getClassLoader(), types.toArray(Class<?>[]::new), new Guard(target));
    }

    private record Guard(Object target) implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                return method.invoke(target, args);
            }
            try {
                return clean(method.invoke(target, args));
            } catch (InvocationTargetException ex) {
                Throwable cause = ex.getCause();
                if (cause instanceof Error error) {
                    throw error;
                }
                Class<?> r = method.getReturnType();
                if (r == ActionResult.class) {
                    return ActionResult.fail(MESSAGE + "\n（" + describe(cause) + "）");
                }
                if (r == LoginResult.class) {
                    return LoginResult.fail("資料庫暫時無法使用，請稍後再試");
                }
                notifyUser(cause);
                if (r == List.class) return List.of();
                if (r == int.class) return 0;
                if (r == long.class) return 0L;
                if (r == boolean.class) return false;
                throw cause; // 例如 now()：沒有安全的預設值
            }
        }
    }

    /** 後端訊息中的規則編號（例如「（C18）」）不顯示給使用者，見 {@link UiStyle#clean(String)}。 */
    private static Object clean(Object value) {
        if (value instanceof ActionResult r) {
            return new ActionResult(r.success(), UiStyle.clean(r.message()));
        }
        if (value instanceof LoginResult r) {
            return new LoginResult(r.success(), UiStyle.clean(r.message()), r.userId(), r.displayName(), r.role());
        }
        if (value instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof NotificationView) {
            return list.stream().map(o -> {
                NotificationView n = (NotificationView) o;
                return new NotificationView(n.notificationId(), n.createdAt(), UiStyle.clean(n.title()),
                        UiStyle.clean(n.message()), n.holdId(), n.entryId(), n.seatLabel(), n.holdExpirationTime(),
                        n.actionable());
            }).toList();
        }
        return value;
    }

    static String describe(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String msg = root.getMessage();
        return root.getClass().getSimpleName() + (msg == null || msg.isBlank() ? "" : "：" + msg);
    }

    private static void notifyUser(Throwable cause) {
        long now = System.currentTimeMillis();
        long last = lastDialog.get();
        if (now - last < DIALOG_INTERVAL_MS || !lastDialog.compareAndSet(last, now)) {
            return;
        }
        Runnable show = () -> {
            Window owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
            JOptionPane.showMessageDialog(owner, MESSAGE + "\n（" + describe(cause) + "）",
                    "系統錯誤", JOptionPane.ERROR_MESSAGE);
        };
        SwingUtilities.invokeLater(show); // 延後顯示，不在畫面重新整理途中跳出對話框
    }
}
