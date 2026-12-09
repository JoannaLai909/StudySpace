> **歷史文件**：本檔是組員 C 早期 phase 3 補丁（領域類別）的說明，內容已過時（例如「解壓縮 ZIP」的安裝方式）；目前正式 UML 只取 7 個核心類別（見 `docs/member-C-backend.md` §9.1）。安裝與執行方式請看 `README.md` §17。

# StudySpace Phase 3 — Java Domain Entity Classes

以使用者完成的 Class Diagram(2) 及 README v4.1 為基礎的 Java 實作。新增九個 Entity、三個 Enum 和一個測試。不取代正式 UML，也不修改 SQLite Schema、UI 或組員 D 的 Lifecycle。

## 安裝
在 StudySpace 專案根目錄解壓縮本 ZIP（不覆蓋同名檔案）：

```bash
unzip -n ~/Downloads/StudySpace_MemberC_Phase3.zip -d .
```

若下載到其他位置，請改成實際路徑。若已有 domain 同名類別，先核對內容，不要直接覆蓋。

將時間判斷接入現有 Phase 2：

```bash
git apply --check phase3-integration.patch && git apply phase3-integration.patch
```

若 check 失敗，表示目前檔案可能與 Phase 2 原版不同。不要強制套用，先核對差異。補丁僅更新 BackendContext 與 ReservationController：將預約日期範圍、時段開始判斷及一般報到期限交給 TimeSlot/Reservation。

```bash
mkdir -p out
javac --release 17 -encoding UTF-8 -cp 'lib/*' -d out $(find src tests -name '*.java')
java -cp 'out:lib/*' studyspace.domain.DomainSmokeTest
java --enable-native-access=ALL-UNNAMED -cp 'out:lib/*' studyspace.db.BackendSmokeTest
```

DomainSmokeTest 已於本環境實際通過（JDK 21，--release 17）。Phase 2、補丁、新增類別、原 UI 及測試亦已使用先前提供的 Service Interface 簽章重建的測試介面完成編譯。重建介面不在 ZIP 中。本環境未執行 JDBC 測試，須本機確認。

## 實作取捨與整合限制
- package `studyspace.domain` 是本次選定的命名。九個 Entity 是可獨立測試的記憶體領域物件，不是 JDBC Row Records。物件建構時加入關聯集合；DAO 若要載入物件圖，須確保相同 ID 使用相同實例並完整載入相關紀錄。不要使用不完整或過時的集合做資料庫交易決策。
- WaitlistEntry 透過 waitlist 取得 studyRoom/date/timeSlot，符合圖中的衍生屬性。Waitlist 按 (room,date,slot) 分組，未新增資料表。getPosition 對非等待項目回傳 0（UI 仍應顯示無順位）。
- 狀態 Enum 沿用 Phase 2 SQLite CHECK 值。（組員 E 更新：ReservationStatus 的 EXPIRED 已刪除。依 C17 報到期限不晚於時段結束，未報到的預約一律由 Lifecycle 記為 NO_SHOW，EXPIRED 不會被使用；HoldStatus 的 EXPIRED 保留。）updateStatus 是記憶體更新，非完整狀態機；跨物件轉換、持久化、釋出遞補都須在 Lifecycle/Controller 單一交易中執行。
- Seat.isAvailable 是保守的占用檢查；尚未經 Lifecycle 處理的 RESERVED/CHECKED_IN/PENDING 狀態仍阻擋座位，以免逾時後跳過候補優先規則。普通預約還需檢查日期、時段、學生資格等。isActive/isPending 則會判斷時間是否已失效；應先同步 Lifecycle。
- C55：確認時間恰好等於時段開始時，視為「時段開始後確認」，報到期限為確認後 10 分鐘（不超過時段結束）。`Reservation.calculateHoldCheckInDeadline`、`SqliteLifecycle.acceptWaitlistOffer` 與 `DemoBackend` 寫法一致。一般報到時間與期限上限依 C15/C17。
- 沒有將所有 DAO 改為 Entity Mapper；目前僅串接上述共用時間邏輯。這樣避免破壞已測試的 SQL、外鍵、交易、C43，以及 D 的工作。其他類別在此階段僅可供後續整合與測試使用。
- （更新）組員 D 已完成 `SqliteLifecycle`，組員 E 已完成報到、管理員功能與正式入口整合；`Main` 預設使用 SQLite 後端，`--demo` 才使用 DemoBackend。
