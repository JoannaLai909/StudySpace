# 組員 E — 報到、管理員功能與系統整合

> 本文件只說明**程式**的執行方式、規則對照與測試，不是正式系統分析成果（State-chart Diagram 另由組員 E 完成）。

## 1. 執行方式

需要 JDK 17 以上，以及 `lib/` 內的三個 JAR（下載指令見 `docs/member-C-backend.md` §2）。

```bash
mkdir -p out
javac --release 17 -encoding UTF-8 -cp 'lib/*' -d out $(find src tests -name '*.java')
java -cp 'out:lib/*' studyspace.Main                       # 正式 SQLite 後端，資料庫 data/studyspace.db
java -cp 'out:lib/*' studyspace.Main data/my-test.db       # 指定資料庫檔案
java -cp 'out:lib/*' studyspace.Main --demo                # DEMO ONLY 記憶體假資料
```

Windows 將 `out:lib/*` 改為 `out;lib/*`。

- 第一次啟動時，若資料庫**完全沒有任何帳號**，會自動建立 TEST ONLY 測試帳號（s001、s002、s003 停用、admin），之後不再建立（`TestAccounts.seedIfEmpty`）。
- 啟動時及每次操作前都會先執行 `SqliteLifecycle.processExpired`（C26）。
- `--demo` 模式沒有管理員功能。

## 2. 新增與修改的檔案

| 檔案 | 說明 |
|---|---|
| `src/studyspace/Main.java` | 預設改接正式 SQLite（`SqliteLauncher` + `SqliteLifecycle`）；`--demo` 保留 DemoBackend；啟動失敗顯示錯誤視窗 |
| `src/studyspace/SqliteLauncher.java` | 首次啟動建立測試帳號；建立 `AdminController` 並傳給 `LoginFrame` |
| `src/studyspace/db/TestAccounts.java` | 新增 `seedIfEmpty`（可重複呼叫） |
| `src/studyspace/ui/port/ReservationService.java` | 新增 `checkIn`；`ReservationView` 新增 `checkInAllowed` |
| `src/studyspace/controller/ReservationController.java` | 實作 `checkIn`；預約成功訊息改顯示自習室名稱與易讀時間 |
| `src/studyspace/dao/ReservationDao.java` | 新增 `checkIn`（狀態 CHECKED_IN、寫入 checked_in_at） |
| `src/studyspace/ui/MyReservationsPanel.java` | 新增「報到」按鈕（只有在報到時間內的預約可按） |
| `src/studyspace/ui/port/AdminService.java` | 管理員服務介面 |
| `src/studyspace/controller/AdminController.java` | 管理員功能的 SQLite 實作 |
| `src/studyspace/dao/AdminDao.java` | 管理員查詢與更新、`admin_action_records` 寫入 |
| `src/studyspace/ui/AdminMainFrame.java`、`AdminPanels.java` | 管理員主畫面：座位管理、所有預約、學生帳號、操作紀錄 |
| `src/studyspace/ui/LoginFrame.java` | 管理員登入進入管理員主畫面；登入在背景執行；服務包上錯誤防護 |
| `src/studyspace/ui/UiGuard.java` | 後端非預期例外不讓畫面當掉：操作回傳失敗訊息、查詢回傳空資料並跳一次錯誤提示 |
| `src/studyspace/ui/UiTasks.java` | 以 SwingWorker 在背景執行資料庫寫入操作，執行中鎖住視窗避免重複按 |
| `src/studyspace/controller/BackendContext.java` | 共用的時間顯示格式與自習室名稱查詢 |
| `src/studyspace/controller/SqliteLifecycle.java` | 只改通知文字：顯示自習室名稱、日期時段與易讀時間（邏輯未改） |
| `src/studyspace/ui/demo/DemoBackend.java` | DEMO 也支援報到 |
| `tests/studyspace/db/IntegrationSmokeTest.java` | 報到、管理員功能、首次建帳號的整合測試 |

## 3. 規則對照

| 規則 | 程式寫法 |
|---|---|
| C54 | 「我的預約」選取預約後按「報到」 |
| C37 | 時段開始前拒絕報到（開始那一秒起可報到） |
| C15／C55 | 報到期限使用預約上已存的 `check_in_deadline`（一般預約或候補確認時算好） |
| C45／C46 | 到達期限那一秒即不可報到；逾期預約由 Lifecycle 轉為 NO_SHOW |
| C38 | 已報到預約仍計入 3 筆上限（沿用既有查詢） |
| C23 | 管理員可查詢、新增、修改、停用／啟用座位；查看、取消預約；管理學生帳號 |
| C33 | 每一項管理員寫入操作都寫入 `admin_action_records`，可在「操作紀錄」頁查看 |
| C34 | 停用座位只改 `enabled`，不刪除歷史預約 |
| C48 | 管理員取消不受 C19 限制，已開始或已報到的預約也可取消 |
| C49 | 座位還有未結束的有效預約時拒絕停用，提示先取消 |
| C51 | 取消原因必填；寫入操作紀錄並以系統通知告知學生 |
| C53 | 停用帳號：先停用再取消其 RESERVED 預約與有效候補並釋出座位，紀錄保留 |
| C57 | 停用座位時，其 PENDING 保留改 CANCELLED，候補恢復 WAITING（登記時間不變 → 原順位），並通知該學生 |
| C58 | 新增座位後，對該自習室每個仍有候補的日期／時段呼叫 `Lifecycle.releaseSeat`（25 分鐘門檻等由組員 D 的邏輯處理） |
| C50 | 新增、修改姓名、停用／啟用、重設密碼（PBKDF2，與登入相同） |

## 4. 需要組員確認的決定

1. **重新啟用座位**比照 C58 視同座位釋出（README 沒有明文）。
2. **停用帳號（C53）**只取消尚未報到（RESERVED）的預約；正在使用中（CHECKED_IN）的預約保留到時段結束。
3. **停用座位、停用帳號**的原因為選填（README 只規定取消預約須填原因）；未填寫記為「（未填寫）」。
4. 停用座位取消保留時，額外發一則系統通知給受影響的候補者（README 未要求，但不違反規則）。
5. **已刪除 ReservationStatus.EXPIRED**（`ReservationStatus.java` 與 `BackendSchema.java` reservations 表的允許狀態）：C17 保證報到期限不晚於時段結束，所以「時段結束仍未報到」一定已過報到期限，Lifecycle 一律記為 NO_SHOW，EXPIRED 永遠不會被使用。候補保留的 `HoldStatus.EXPIRED` 有在使用，保留不變。舊版程式建立的資料庫仍允許此值但不會被寫入，可直接使用，也可刪除 `data/studyspace.db` 讓程式重建。
6. 首次啟動自動建立 TEST ONLY 帳號（只在完全沒有帳號時）。正式交付時若不希望有預設帳號，可移除 `SqliteLauncher` 第 2 步。
7. 一般查詢（重新整理畫面）仍在畫面執行緒執行（本機 SQLite 很快）；會寫入資料或驗證密碼的操作才放到背景執行緒。

## 5. 測試

```bash
java -cp 'out:lib/*' studyspace.db.IntegrationSmokeTest
```

預期輸出：`PASS: check-in, admin seats/reservations/accounts, action records, first-run seeding`。
既有四個測試（DomainSmokeTest、DatabaseSmokeTest、BackendSmokeTest、SqliteLifecycleSmokeTest）也全部通過。
