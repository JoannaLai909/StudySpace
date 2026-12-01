package studyspace.ui.port;

/**
 * 登入畫面所需的服務介面。
 *
 * <p>UI 只依賴這個介面；正式的帳號資料與 SQLite 存取由組員 C 實作後替換。
 */
public interface AuthService {

    /** 使用者角色（對應 README §3：Student / Admin）。 */
    enum Role { STUDENT, ADMIN }

    /** 登入結果。失敗時 role、userId 為 null。 */
    record LoginResult(boolean success, String message, String userId, String displayName, Role role) {
        public static LoginResult ok(String userId, String displayName, Role role) {
            return new LoginResult(true, "登入成功", userId, displayName, role);
        }

        public static LoginResult fail(String message) {
            return new LoginResult(false, message, null, null, null);
        }
    }

    /**
     * 驗證帳號密碼。實作端不可保存或記錄明文密碼（README §16 第 8 點）。
     *
     * @param password 呼叫端用完後會清空此陣列
     */
    LoginResult login(String account, char[] password);
}
