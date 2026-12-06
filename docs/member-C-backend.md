# 組員 C — SQLite 資料庫、Domain Classes 與後端控制器

> 本文件為程式建置、測試及跨組員整合說明，不取代正式 CRC Cards、Class Diagram 或 UCD。正式分析成果另由組員確認。

## 1. 已建立的程式與功能

| 路徑（相對於專案根目錄） | 功能 |
|---|---|
| `src/studyspace/db/` | SQLite 連線、Schema、參考資料初始化、交易控制、測試帳號 |
| `src/studyspace/dao/` | 帳號、自習室／座位／時段、預約、候補、保留、通知的資料存取 |
| `src/studyspace/security/PasswordHasher.java` | 帳號密碼雜湊及驗證（PBKDF2） |
| `src/studyspace/controller/AuthenticationController.java` | `AuthService`：登入驗證與停用帳號檢查 |
| `src/studyspace/controller/ReservationController.java` | `ReservationService`：查詢座位、建立／查詢／取消預約、同時段候補查詢 |
| `src/studyspace/controller/WaitlistController.java` | `WaitlistService`：候補登記、順位及紀錄查詢、取消、通知查詢；候補確認委派 Lifecycle |
| `src/studyspace/controller/BackendContext.java` | 共用 DAO、時鐘、交易與逾期處理入口 |
| `src/studyspace/controller/Lifecycle.java` | 組員 D 的逾期、釋位、遞補及候補確認整合介面 |
| `src/studyspace/domain/` | 9 個 Entity、3 個狀態 Enum，以及可獨立測試的領域邏輯 |
| `src/studyspace/SqliteLauncher.java` | 正式 SQLite 後端啟動入口初版，待 Lifecycle 整合 |
| `tests/studyspace/db/`、`tests/studyspace/domain/` | DatabaseSmokeTest、BackendSmokeTest、DomainSmokeTest |

Domain Classes：Student、StudyRoom、Seat、TimeSlot、Reservation、Waitlist、WaitlistEntry、TemporarySeatHold、Notification。狀態類別為 ReservationStatus、WaitlistEntryStatus、HoldStatus。

目前資料庫交易仍以 DAO 及 SQL 為主；TimeSlot 與 Reservation 的共用時間邏輯已接入 Controller，並非所有 DAO 都已轉換為 Domain Entity Mapper。

## 2. 建置及執行（macOS/Linux，JDK 17 以上）

詳細說明見根目錄 `SETUP.md`、`PHASE3.md`。已安裝依賴的組員可直接進行編譯，不須再下載。新環境在專案根目錄執行：

```bash
mkdir -p lib out
curl -fL https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.50.3.0/sqlite-jdbc-3.50.3.0.jar -o lib/sqlite-jdbc-3.50.3.0.jar
curl -fL https://repo.maven.apache.org/maven2/org/slf4j/slf4j-api/1.7.36/slf4j-api-1.7.36.jar -o lib/slf4j-api-1.7.36.jar
curl -fL https://repo.maven.apache.org/maven2/org/slf4j/slf4j-nop/1.7.36/slf4j-nop-1.7.36.jar -o lib/slf4j-nop-1.7.36.jar
javac --release 17 -encoding UTF-8 -cp 'lib/*' -d out $(find src tests -name '*.java')
```

目前 UI 的原有 Demo 啟動入口保留：

```bash
java -cp 'out:lib/*' studyspace.Main
```

**注意：此指令目前仍啟動 DemoBackend，並非正式 SQLite 後端。** 正式入口待真實 Lifecycle 完成後再由組員共同接線，不要以空白 Lifecycle 取代。

### Windows PowerShell

先將相同版本的三個 JAR 放入 `lib/`，然後執行：

```powershell
New-Item -ItemType Directory -Force out | Out-Null
$sources = Get-ChildItem src,tests -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac --release 17 -encoding UTF-8 -cp 'lib/*' -d out $sources
java -cp 'out;lib/*' studyspace.Main
```

## 3. 初始化測試資料庫及帳號

僅在獨立測試資料庫執行，不要對正式資料使用測試帳號初始化程式。

```bash
java -cp 'out:lib/*' studyspace.db.TestAccounts --test-only data/studyspace-test.db
```

| 帳號 | 測試密碼 | 狀態 |
|---|---|---|
| s001 | test123 | 學生 |
| s002 | test123 | 學生 |
| s003 | test123 | 停用學生（應拒絕登入） |
| admin | admin123 | 管理員（完整管理功能待整合） |

已取得初始化訊息：`TEST ONLY accounts initialized (existing accounts preserved).` 現有帳號不會被覆蓋；測試帳號與 Demo 資料是不同的資料來源。

資料庫包含 accounts、study_rooms、seats、time_slots、reservations、waitlist_entries、temporary_seat_holds、notifications、admin_action_records 等 9 張業務表，以及 app_metadata 內部表。Waitlist 依自習室、日期、時段分組，不另建一張表。初始自習室座位數為 10／15／20，座位標籤暫用 A-01 等格式，依團隊決議調整。

## 4. 規則與實作範圍

- 預約：日期七天範圍及時段開始限制（C35、C36）、座位可用性再次檢查、有效預約上限及衝突檢查（C18）、一般報到期限（C15）、開始前才能取消（C19）。
- 候補：額滿才可登記（C39）、有效候補上限（C52）、候補及預約重疊限制（C20、C27）、候補依登記時間及 ID 排序（C32）。
- 同時段候補：UI 先提醒，預約成功後於同一交易取消自身同時段候補（C43）。保留歷史紀錄（C44）。
- 資料庫：外鍵、唯一性限制、預約與保留互斥檢查；跨 DAO 寫入共用交易，發生非預期 SQL 錯誤時 rollback。

上述為已建立程式的範圍，完整規則仍以最新版 README 及組員共同確認結果為準；逾期後狀態是否正確更新依賴真實 Lifecycle。

## 5. 測試方式

編譯完成後執行：

```bash
java -cp 'out:lib/*' studyspace.domain.DomainSmokeTest
java -cp 'out:lib/*' studyspace.db.DatabaseSmokeTest
java -cp 'out:lib/*' studyspace.db.BackendSmokeTest
```

Windows 將 runtime classpath 改成 `out;lib/*`。若使用支援 native-access 選項的較新 JDK 且出現 SQLite native access 警告，可在 `-cp` 前加入 `--enable-native-access=ALL-UNNAMED`。

| 測試 | 涵蓋項目 |
|---|---|
| DomainSmokeTest | 時間規則、報到資格、座位可用性、順位、保留紀錄及通知 |
| DatabaseSmokeTest | 初始化、外鍵、座位標籤唯一性、重開資料庫持久化 |
| BackendSmokeTest | 登入、座位查詢、預約上限、座位衝突、取消 rollback、候補、C43、持久化 |

測試採用獨立資料庫／測試資料，不需要修改正式 UI。BackendSmokeTest 使用測試替身 Lifecycle，不能證明真實的逾期遞補流程已完成。組員 C 已回報測試帳號初始化成功；合併後最新版本三項 PASS 完整紀錄應由組員執行並保留。

## 6. 與組員 A、B 的整合

保留現有 `ui/port/` 服務介面，不需重寫畫面。正式接線時 `LoginFrame` 建構子順序為 `AuthService, WaitlistService, ReservationService`。

- A：登入、候補登記、候補通知等畫面透過 AuthService、WaitlistService 呼叫正式 Controller。
- B：座位查詢、預約、我的預約及取消透過 ReservationService 呼叫正式 Controller，C43 提醒仍由既有 UI 負責。
- 不要在 UI 直接存取 SQLite 或以 UI 倒數計時決定候補是否仍有效；正式狀態由後端驗證。

## 7. 與組員 D、E 的整合

`Lifecycle.java` 現有介面如下（實作須沿用 caller 的 Connection）：

```java
void processExpired(Connection c, LocalDateTime now) throws SQLException;
void releaseSeat(Connection c, long seatId, LocalDate date,
                 int slotNo, LocalDateTime now) throws SQLException;
ActionResult acceptWaitlistOffer(Connection c, String studentId,
                                 long holdId, LocalDateTime now) throws SQLException;
```

- `processExpired`：啟動、登入及相關查詢／操作前處理保留逾期、未報到、時段結束、候補失效等（C26）。
- `releaseSeat`：釋位後依順位、資格及剩餘至少 25 分鐘等規則處理候補保留及通知；無合格候補時遵守時段開始後限制。
- `acceptWaitlistOffer`：驗證擁有者、期限、狀態、座位及資格；先標記保留 ACCEPTED，再建立正式預約，使用同一交易更新候補及通知（避免 SQL 互斥限制）。C42 若需讓失效紀錄持久化，更新後回傳失敗結果；非預期 SQL 例外則應拋出以 rollback。
- 不得自行關閉／提交 caller 的 Connection 或另開第二個 writer；使用相同 Database 與 Clock。報到服務介面、狀態轉換以及 C55 恰好在時段開始時的期限規則，需由團隊確認。
- 組員 E 及相關負責人：確認正式啟動流程、報到 UI、管理員功能、整體驗收及錯誤提示。待真實 Lifecycle 完成後，再由 Main 呼叫 `SqliteLauncher.launch(databasePath, lifecycle)`，使用測試資料庫驗證整合。

## 8. 待完成及版本管理

- [ ] 確認真實 Lifecycle 已接入，測試逾期、釋位遞補、候補確認及報到。
- [ ] 確認管理員相關功能與服務介面。
- [ ] 以測試資料庫完成正式 UI 整合及全系統驗收。
- [ ] 核對 CRC Cards、Class Diagram 與其他組員 UCD、Sequence、State-chart 的一致性。

本階段提交於 `member-c-backend`，團隊完成整合後再共同決定合併到 main。不要提交 `out/`、SQLite 資料庫、真實帳密；`lib/` 依團隊依賴管理方式處理，已手動套用的 `phase3-integration.patch` 不需重複執行。先核對 `git status` 及實際差異再提交。

# 9. 系統塑模交接注意事項

## 9.1 CRC Cards 與 Class Diagram

目前已建立 15 個核心分析類別：
- Entity Classes：9 個
- Controller Classes：3 個
- Boundary Classes：3 個

CRC Cards 已依照課程範例完成正面及背面格式，正式 PDF 不包含組內交接附錄。

### 待核對事項

| Class | 注意事項 |
|---|---|
| Student | 與 Notification 的 Association 是否需要列入 Collaborators。 |
| StudyRoom | 與 Waitlist 的 Association 是否需要列入 Collaborators。 |
| TimeSlot | 確認是否需要其他 Collaborators，若無則填寫 None。 |
| WaitlistEntry | studyRoom、date、timeSlot 為衍生屬性，透過 Waitlist 取得。 |
| TemporarySeatHold | 核對 Seat、Notification 是否需要列入 Collaborators。 |
| Notification | 核對 TemporarySeatHold 與 ReservationController 的合作關係。 |
| AuthenticationController | PasswordHasher、AccountDao 屬於實作層，未納入目前分析類別圖。 |
| ReservationController | 核對 Student、TimeSlot 與其他類別的合作關係。 |
| WaitlistController | 核對 TemporarySeatHold 及 ReservationController 的合作方向。 |

上述事項須由組員依實際流程共同確認。

## 9.2 Use Case 一致性

- Make Reservation 已確認為 UC-01。
- 其餘 Use Cases 暫時使用正式英文名稱，待組員統一編號。
- Class Diagram 目前以座位預約及候補相關核心流程為主。
- NotificationPanel、MyReservationsPanel 及管理員相關類別尚未納入目前分析類別圖。
- 若需要擴大塑模範圍，應同步更新 CRC Cards 與 Class Diagram。

## 9.3 後續組員注意事項

### Sequence Diagram

- [ ] 確認使用的物件皆有對應的 Class。
- [ ] 確認訊息名稱與 Class Diagram 的 Operations 一致。
- [ ] 確認物件間的合作關係與 CRC Cards 一致。
- [ ] 確認正常及例外流程符合 UCD、Activity Diagram。
- [ ] 確認 C43 為預約成功後才取消自身同時段候補。

### State-chart Diagram

- [ ] 確認 ReservationStatus 的狀態轉換。
- [ ] 確認 WaitlistEntryStatus 的狀態轉換。
- [ ] 確認 HoldStatus 的狀態轉換。
- [ ] 核對報到期限、保留期限及逾期處理規則。
- [ ] 確認狀態轉換與 Sequence Diagram、README 一致。

### 程式整合

- [ ] 完成 Lifecycle 的逾期處理、座位釋放及候補遞補。
- [ ] 完成候補確認與報到功能。
- [ ] 完成管理員相關功能。
- [ ] 將正式 SQLite Backend 接入 Main。
- [ ] 執行完整系統測試。

目前 Main 仍使用 DemoBackend，不代表正式 SQLite 後端已完成全部整合。

## 9.4 文件管理

| 文件 | 用途 |
|---|---|
| StudySpace_CRC_Submission.pdf | 正式 CRC Cards 繳交文件 |
| StudySpace_CRC_Reviewed.docx | CRC Cards 可編輯原始檔 |
| Class Diagram | 正式類別圖與後續塑模依據 |
| member-C-backend.md | 組員 C 的程式及塑模交接說明 |
| SETUP.md | 開發環境建置說明 |
| PHASE3.md | Domain Classes 實作說明 |

若後續修改類別、方法、狀態或合作關係，須同步更新相關分析文件及程式。正式繳交前應由全組確認各項模型的一致性。
