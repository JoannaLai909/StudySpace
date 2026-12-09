# 組員 A — 登入、候補登記、候補通知畫面（Java Swing）

> 本文件只說明**程式**的執行方式與規則對照，不是正式系統分析成果。
> 系統簡介、Use Case Diagram 等分析成果依 README §14 由組員自行完成。

## 執行方式

需要 Java 17 以上（開發時使用 Java 21），以及 `lib/` 內的 SQLite JDBC。完整編譯與執行方式見 README §17。
只看畫面、不需要資料庫時可用 DEMO 模式：

```bash
javac --release 17 -encoding UTF-8 -cp 'lib/*' -d out $(find src -name '*.java')
java -cp 'out:lib/*' studyspace.Main --demo
```

## TEST ONLY 測試帳號

| 帳號 | 密碼 | 角色 |
|---|---|---|
| s001 | test123 | Student（`--demo` 模式登入後有一筆待確認的候補保留） |
| s002 | test123 | Student |
| s003 | test123 | 已停用的 Student，用來測試無法登入（C53） |
| admin | admin123 | Admin（管理員畫面由組員 E 完成；`--demo` 模式不提供） |

登入畫面不顯示測試帳號（組員 E 已移除），請依上表輸入。
程式內只保存密碼雜湊值；以上為假資料，不得使用真實學生資料。

## 檔案結構

| 檔案 | 說明 |
|---|---|
| `src/studyspace/Main.java` | 程式進入點 |
| `src/studyspace/ui/LoginFrame.java` | 登入畫面 |
| `src/studyspace/ui/StudentMainFrame.java` | 學生主畫面（分頁：座位預約／我的預約／候補登記／候補通知；座位預約與我的預約由組員 B 加入，見 `docs/member-B-reservation.md`） |
| `src/studyspace/ui/WaitlistPanel.java` | 候補登記畫面 |
| `src/studyspace/ui/NotificationPanel.java` | 候補通知畫面（15 分鐘確認倒數） |
| `src/studyspace/ui/UiStyle.java` | 共用樣式 |
| `src/studyspace/ui/BookingDateOption.java` | 預約與候補共用的日期選項（今天起 7 天，C36；程式跨過午夜時自動更新） |
| `src/studyspace/ui/port/AuthService.java` | 登入服務介面 |
| `src/studyspace/ui/port/WaitlistService.java` | 候補服務介面 |
| `src/studyspace/ui/demo/DemoBackend.java` | **DEMO ONLY** 記憶體假資料後端 |
| `src/studyspace/ui/demo/DemoControls.java` | **DEMO ONLY** 模擬座位釋出 |

## 與其他組員的整合方式

畫面只依賴 `AuthService` 與 `WaitlistService` 兩個介面，介面中的 record 只是畫面要顯示的資料，
**不是正式 Class Diagram**。

- 組員 C 的 `AuthenticationController`、`WaitlistController` 已實作這兩個介面；`Main.java` 預設使用 SQLite 後端，`--demo` 才使用 `DemoBackend`。
- 組員 D 負責座位釋出、保留逾時後遞補下一位（C10 / C22）。`DemoBackend` 沒有實作遞補。
- 組員 E 整合 UI 時，可直接使用 `StudentMainFrame` 的分頁加入其他畫面。

## 程式已套用的已確認規則

C08、C09、C11、C16、C17、C18、C20、C21、C24、C25、C27、C29、C30、C32、C35、C36、C39、C42、C44、C45、C46、C47、C52、C53、C55。

## README v3.1 新規則（C35–C40），程式已套用

| 規則 | 問題 | 決議與程式寫法 |
|---|---|---|
| C36 | 可以提前幾天預約／候補？ | 今天起 7 天內（含當天）：`WaitlistService.BOOKING_WINDOW_DAYS = 7`，介面與服務端都會檢查 |
| C35 | 時段開始後是否還能預約／登記候補？ | 不可：時段開始後「登記候補」按鈕停用，服務端也會拒絕 |
| C37 | 可以提前報到嗎？ | 不可（報到程式由組員 D 負責） |
| C38 | 已報到但未結束的預約算 3 筆上限嗎？ | 算 |
| C39 | 是否額滿才能候補？ | 是（v3.9 修改）：有空位時「登記候補」按鈕停用，服務端也會拒絕 |

## README v3.2 新規則（C41–C51）與本程式的關係

| 規則 | 內容 | 程式寫法 |
|---|---|---|
| C42 | 資格不符時候補失效 | 確認時或模擬釋出時資格不符，候補狀態改為「資格不符，候補失效」 |
| C44 | 失效紀錄保留不刪除 | 所有候補與保留只改狀態，紀錄表格仍看得到 |
| C45 | 期限當下即逾時 | 到達確認期限的那一秒就不能確認 |
| C46 | 時間精確到秒 | 全部使用 `LocalDateTime` 比較，倒數顯示到秒 |
| C47 | 時段結束一律失效 | 時段結束後，等待中的候補改為「時段結束，候補失效」 |
| C43 | 預約同時段自動取消候補 | 屬於預約程式（組員 B），本程式未涉及 |
| C41、C48–C51 | 結束使用、管理員操作、帳號管理 | 屬於其他組員負責的畫面，本程式未涉及 |

## README v3.4 新規則（C52–C54）

| 規則 | 內容 | 程式寫法 |
|---|---|---|
| C52 | 每人最多 3 筆有效候補 | 登記第 4 筆時拒絕；候補登記畫面有提示 |
| C53 | 停用帳號無法登入 | 密碼正確但帳號停用時顯示「此帳號已停用」；取消其預約與候補屬於管理員畫面 |
| C54 | 登入後按「報到」 | 屬於報到程式（組員 D），本程式未涉及 |

## README v3.7 新規則（C55）

| 規則 | 內容 | 程式寫法 |
|---|---|---|
| C55 | 時段開始前確認候補 → 依一般預約開始後 15 分鐘內報到；開始後確認 → 確認後 10 分鐘內報到 | `acceptWaitlistOffer` 依確認時間是否早於時段開始，計算不同的報到期限 |

目前 README §7 只剩「座位編號格式」交由組員 C 決定；本程式暫用 `A-01` 格式顯示。
