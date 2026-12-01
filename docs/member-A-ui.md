# 組員 A — 登入、候補登記、候補通知畫面（Java Swing）

> 本文件只說明**程式**的執行方式與規則對照，不是正式系統分析成果。
> 系統簡介、Use Case Diagram 等分析成果依 README §14 由組員自行完成。

## 執行方式

需要 Java 17 以上（開發時使用 Java 21）。在專案根目錄執行：

```bash
javac -encoding UTF-8 -d out $(find src -name '*.java')
java -cp out studyspace.Main
```

## TEST ONLY 測試帳號

| 帳號 | 密碼 | 角色 |
|---|---|---|
| s001 | test123 | Student（登入後有一筆待確認的候補保留） |
| s002 | test123 | Student |
| admin | admin123 | Admin（管理員畫面由其他組員負責，尚未整合） |

登入畫面下方也列有這張表，按「帶入」會自動填好帳號和密碼。
程式內只保存密碼雜湊值；以上為假資料，不得使用真實學生資料。

## 檔案結構

| 檔案 | 說明 |
|---|---|
| `src/studyspace/Main.java` | 程式進入點 |
| `src/studyspace/ui/LoginFrame.java` | 登入畫面 |
| `src/studyspace/ui/StudentMainFrame.java` | 學生主畫面（分頁：候補登記／候補通知） |
| `src/studyspace/ui/WaitlistPanel.java` | 候補登記畫面 |
| `src/studyspace/ui/NotificationPanel.java` | 候補通知畫面（15 分鐘確認倒數） |
| `src/studyspace/ui/UiStyle.java` | 共用樣式 |
| `src/studyspace/ui/port/AuthService.java` | 登入服務介面 |
| `src/studyspace/ui/port/WaitlistService.java` | 候補服務介面 |
| `src/studyspace/ui/demo/DemoBackend.java` | **DEMO ONLY** 記憶體假資料後端 |
| `src/studyspace/ui/demo/DemoControls.java` | **DEMO ONLY** 模擬座位釋出 |

## 與其他組員的整合方式

畫面只依賴 `AuthService` 與 `WaitlistService` 兩個介面，介面中的 record 只是畫面要顯示的資料，
**不是正式 Class Diagram**。

- 組員 C 完成正式類別與 SQLite 後，提供這兩個介面的實作，並在 `Main.java` 換掉 `DemoBackend`。
  若正式類別名稱或欄位不同，請告訴組員 A 調整介面。
- 組員 D 負責座位釋出、保留逾時後遞補下一位（C10 / C22）。`DemoBackend` 沒有實作遞補。
- 組員 E 整合 UI 時，可直接使用 `StudentMainFrame` 的分頁加入其他畫面。

## 程式已套用的已確認規則

C08、C09、C11、C16、C17、C18、C20、C21、C24、C25、C27、C29、C30、C32、C35、C36、C39。

## README v3.1 新規則（C35–C40），程式已套用

| 規則 | 問題 | 決議與程式寫法 |
|---|---|---|
| C36 | 可以提前幾天預約／候補？ | 今天起 7 天內（含當天）：`WaitlistService.BOOKING_WINDOW_DAYS = 7`，介面與服務端都會檢查 |
| C35 | 時段開始後是否還能預約／登記候補？ | 不可：時段開始後「登記候補」按鈕停用，服務端也會拒絕 |
| C37 | 可以提前報到嗎？ | 不可（報到程式由組員 D 負責） |
| C38 | 已報到但未結束的預約算 3 筆上限嗎？ | 算 |
| C39 | 是否額滿才能候補？ | 否：時段開始前隨時可以候補；有空位時，確認視窗會提醒可以直接預約 |

## 程式中仍標註的待決事項（需五位組員決定）

| README | 問題 | 目前程式的暫定寫法 |
|---|---|---|
| §7.2 | 確認時資格不符，候補紀錄應保留、暫停或失效？ | 保持原狀 |
| §7.3 | 剛好在確認期限當下按確認是否有效？ | 到達期限即視為逾時 |

決定後請更新 README，並通知組員 A 修改程式。
