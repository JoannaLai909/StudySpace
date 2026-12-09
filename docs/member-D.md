# 組員 D — 逾期處理與候補遞補

## 1. 已建立的程式與功能

組員 D 實作了組員 C 預留的 `Lifecycle` 介面，負責系統在時間推移與狀態變更時的資料庫交易邏輯，包含逾期清理、座位釋出後的自動遞補，以及學生確認候補保留的完整流程。

| 路徑（相對於專案根目錄） | 功能說明 |
|---|---|
| `src/studyspace/controller/SqliteLifecycle.java` | `Lifecycle` 介面的正式 SQLite 實作，涵蓋 `processExpired`、`releaseSeat` 與 `acceptWaitlistOffer` |
| `tests/studyspace/db/SqliteLifecycleSmokeTest.java` | 針對固定時鐘（Clock）的整合冒煙測試，驗證釋位遞補、逾期順延、資格篩選、未報到釋出、25 分鐘門檻與邊界時間 |

## 2. 核心方法與交易設計

所有資料庫操作皆沿用呼叫端（Caller）傳入的 `Connection`，不在內部自行關閉或提交交易，確保跨表寫入具備原子性（Atomicity）並避免 SQL 互斥衝突：

- **`processExpired(Connection c, LocalDateTime now)`**：
  - 將已達結束時間的等待中／保留中候補標記為 `SLOT_ENDED`，並將對應 `PENDING` 保留標記為 `EXPIRED`。
  - 將已達結束時間的已報到（`CHECKED_IN`）預約標記為 `COMPLETED`。
  - 將超過報到期限或時段已結束仍未報到（`RESERVED`）的預約標記為 `NO_SHOW`，並收集釋出的座位觸發 `releaseSeat`。
  - 將已過 15 分鐘確認期限（且時段尚未結束）的 `PENDING` 保留標記為 `EXPIRED`、候補標記為 `HOLD_EXPIRED`，並收集釋出的座位觸發 `releaseSeat` 遞補下一位。
- **`releaseSeat(Connection c, long seatId, LocalDate date, int slotNo, LocalDateTime now)`**：
  - 檢查座位與時段有效性，確認距離時段結束尚有 **至少 25 分鐘**（`!now.plusMinutes(25).isAfter(slotEnd)`）且座位目前可用。
  - 依 `registered_at, entry_id` 順序掃描 `WAITING` 候補名單；若候補者資格不符（帳號停用、有效預約達 3 筆或同時段已有重疊預約），將其標記為 `INELIGIBLE` 並繼續尋找下一位。
  - 找到首位合格候補者後，建立 15 分鐘有效期的 `TemporarySeatHold`（`PENDING`），將候補狀態改為 `HOLD_OFFERED`，並寫入一筆「候補座位保留通知」。
- **`acceptWaitlistOffer(Connection c, String studentId, long holdId, LocalDateTime now)`**：
  - 驗證擁有者、狀態（`PENDING` / `HOLD_OFFERED`）、時段是否結束、是否超過 15 分鐘保留期限，以及確認當下的學生資格與座位可用性。
  - 若逾時或資格不符，更新為對應失效狀態（`HOLD_EXPIRED` / `INELIGIBLE`）並立即呼叫 `releaseSeat` 釋出座位給下一位；更新狀態後回傳失敗的 `ActionResult`，確保失效紀錄在交易中持久化。
  - 驗證通過後，依確認時間計算報到期限：若早於時段開始（`now.isBefore(slotStart)`），套用一般預約期限（時段開始後 15 分鐘）；若於時段開始當下或之後確認，套用確認後 10 分鐘（不超過時段結束）。
  - 依序將保留標記為 `ACCEPTED`、建立 `RESERVED` 正式預約（寫入 `source_hold_id`）、將候補標記為 `CONFIRMED`，並發送「候補確認成功」通知。

## 3. 程式已套用的規則

| 規則 | 內容 | `SqliteLifecycle` 實作方式 |
|---|---|---|
| C10 / C22 | 取消預約、未報到或保留逾時後，依序遞補下一位候補 | `processExpired` 與 `releaseSeat` 依登記時間及 ID 順序建立 15 分鐘保留與通知 |
| C15 / C55 | 報到期限計算（開始前確認 vs 開始後確認） | `acceptWaitlistOffer` 判斷 `now.isBefore(slotStart)`，分別給予「開始 + 15 分鐘」或「確認 + 10 分鐘（上限為時段結束）」；恰好在時段開始那一秒視為開始後（10 分鐘） |
| C26 / C47 | 時段結束與各項逾期狀態自動清理 | `processExpired` 統一處理 `SLOT_ENDED`、`NO_SHOW`、`COMPLETED` 與 `HOLD_EXPIRED` |
| C30 | 距離時段結束不足 25 分鐘不再釋出遞補 | `releaseSeat` 檢查 `now.plusMinutes(25).isAfter(slotEnd)`，不足 25 分鐘直接返回 |
| C32 | 候補依登記時間與流水號排序 | SQL 查詢使用 `ORDER BY registered_at, entry_id` |
| C35 | 時段開始後無合格候補時，釋出座位不開放一般預約 | `releaseSeat` 找不到合格候補時不建立保留，且一般查詢依時段開始規則阻擋預約 |
| C42 | 資格不符時候補失效 | `releaseSeat` 掃描與 `acceptWaitlistOffer` 確認時皆重新檢查帳號啟用、3 筆上限與時段重疊，不符即改為 `INELIGIBLE` |
| C44 | 失效與歷史紀錄保留不刪除 | 所有逾期、取消、不符資格與確認紀錄僅更新 `status` 欄位，不執行 `DELETE` |
| C45 / C46 | 時間精確到秒、期限當下即逾時 | 全程以 `LocalDateTime` 與 `!now.isBefore(deadline)` 判斷，到達期限那一秒即視為逾時 |

## 4. 執行測試方式

編譯完成後（需包含 `lib/` 下的 SQLite JDBC 依賴，詳見 `member-C-backend.md`），執行整合冒煙測試：

```bash
java -cp 'out:lib/*' studyspace.db.SqliteLifecycleSmokeTest
```

Windows PowerShell 請將 classpath 改為 `out;lib/*`。測試完成後會輸出：
`PASS: SQLite lifecycle allocation, expiry, eligibility and acceptance`

### 測試涵蓋項目（`SqliteLifecycleSmokeTest`）

- [x] **1. `testReleaseAndAccept`**：座位釋出後首位候補收到保留與通知，確認後轉為 `RESERVED` 預約並套用一般報到期限。
- [x] **2. `testHoldExpiryAdvancesQueue`**：首位候補超過 15 分鐘未確認時，原紀錄轉為 `HOLD_EXPIRED` / `EXPIRED`，並自動遞補第二位候補。
- [x] **3. `testIneligibleCandidateIsSkipped`**：首位候補已有重疊時段預約時，釋位時自動標記為 `INELIGIBLE` 並跳過，由第二位合格者取得保留。
- [x] **4. `testNoShowReleasesSeat`**：超過報到期限未報到時，原預約轉為 `NO_SHOW`，座位自動釋出並遞補第一位候補。
- [x] **5. `testTwentyFiveMinuteThreshold`**：距離時段結束剛好剩 25 分鐘允許遞補；剩 24 分 59 秒時不再建立候補保留。
- [x] **6. `testSlotEndExpiresRecords`**：時段結束當下，等待中／保留中候補轉為 `SLOT_ENDED`、`PENDING` 保留轉為 `EXPIRED`、已報到預約轉為 `COMPLETED`。
- [x] **7. `testAfterStartWithoutEligibleCandidate`**：時段開始後釋出座位且無合格候補時，不建立保留，且該座位不會重新開放給一般學生預約。
- [x] **8. `testConfirmationAtSlotStart`**：恰好在時段開始那一秒確認候補，套用「確認後 10 分鐘」的報到期限。

## 5. 跨組員整合與塑模對照

- **與組員 C 的整合**：
  - `SqliteLifecycle` 已完整實作 `Lifecycle` 介面，可直接傳入 `SqliteLauncher.launch(databasePath, new SqliteLifecycle())` 替換原有的 Demo 後端。
  - `BackendContext` 在執行查詢或寫入前呼叫 `processExpired` 時，即可自動驅動所有逾期與遞補狀態更新。
- **與 Sequence Diagram 的一致性**：
  - 核心用例 Make Reservation 的 Sequence Diagram（`docs/uml/SequenceDiagram.png`）除畫面物件 `:ReservationPanel` 外（依課程範例，畫面不列入類別圖），其餘物件都是類別圖的類別：`ReservationController`、`TimeSlot`、`StudyRoom`、`Seat`、`Student`、`WaitlistEntry`、`Reservation`；Log In 與 Join Waitlist 以 `ref` 表示，並包含 C43 預約成功後自動取消同時段候補。
  - 後續繪製「候補確認（Accept Waitlist Offer）」與「逾期／釋位遞補（Process Expired / Release Seat）」的 Sequence Diagram 時，訊息名稱與狀態轉換應對照 `SqliteLifecycle` 的實作細節。
- **待團隊確認事項**：
  - [ ] 確認 C55 在「恰好等於時段開始時間（`now.equals(slotStart)`）」時採用 10 分鐘報到期限是否為最終共識（目前與 `DemoBackend` 一致）。
  - [ ] 確認報到功能（`CheckInService` / UI 按鈕）由哪位組員接線至 `SqliteLauncher` 啟動後的學生主畫面。
