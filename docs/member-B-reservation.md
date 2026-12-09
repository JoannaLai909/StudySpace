# 組員 B — 座位查詢、預約、取消預約（Java Swing）

> 本文件只說明**程式**的執行方式、規則對照與測試紀錄，不是正式系統分析成果。

## 執行方式

```bash
javac -encoding UTF-8 -d out $(find src -name '*.java')
java -cp out studyspace.Main
```

以 `s002 / test123` 登入後，左側「預約服務」有「座位預約」與「我的預約」兩頁。

## 檔案

| 檔案 | 說明 |
|---|---|
| `src/studyspace/ui/port/ReservationService.java` | 座位查詢、預約、取消的服務介面 |
| `src/studyspace/ui/ReservationPanel.java` | 座位預約畫面（Search Seats、Make Reservation、額滿時 Join Waitlist） |
| `src/studyspace/ui/MyReservationsPanel.java` | 我的預約畫面（預約紀錄、Cancel Reservation） |
| `src/studyspace/ui/demo/DemoBackend.java` | DEMO 後端：新增 `ReservationService` 實作 |

## 與其他組員的整合

- 組員 C：完成 SQLite 後，提供 `ReservationService` 的正式實作即可替換。座位編號暫用 `A-01` 格式（README §7.5）。
- 組員 D：`DemoBackend.releaseSeat()` 目前是空的；取消預約後的候補保留與遞補（C10、C22、C30、C42、C56）由組員 D 實作。
- 組員 E：主畫面已加入「座位預約」「我的預約」兩頁。

## 程式已套用的規則

C03、C15、C18、C19、C24、C27、C28、C35、C36、C38、C39、C41、C43、C44、C46，以及 README §13.5（寫入前再次檢查座位）。

## 手動測試紀錄

測試日期：2026-12-04　測試帳號：s002、s001

### 查詢座位（Search Seats）
- [x] 1. 登入後預設進入「座位預約」頁
- [x] 2. 三間自習室座位數為 10／15／20（C24）
- [x] 3. 日期只能選今天起 7 天（C36）
- [x] 4. 已開始的時段座位全灰、無法預約（C35）
- [x] 5. 額滿時段顯示「已額滿」與登記候補按鈕；有空位時不顯示候補按鈕（C39）

### 預約（Make Reservation）
- [x] 6. 確認視窗按「取消」不建立預約
- [x] 7. 正常預約成功，顯示報到期限（時段開始 + 15 分鐘，C15），座位變灰
- [x] 8. 同時段不同自習室預約被拒（C18）
- [x] 9. 不同日期的相同時段可以預約
- [x] 10. 第 4 筆有效預約被拒（C18）

### 取消預約（Cancel Reservation）
- [x] 11. 未選取時取消按鈕不能按
- [x] 12. 取消後狀態變「已取消」，紀錄保留；已取消的紀錄不能再取消（C19、C44）
- [x] 13. 取消後座位恢復可預約，有效預約數減少

### 預約與候補
- [x] 14. 額滿時從預約畫面登記候補成功（Join Waitlist <<extend>>）
- [x] 15. 預約同時段時先提醒，成功後自動取消自己的候補（C43）
- [x] 16. 不同學生的預約不會互相顯示；s001 預約重疊時段被拒

### 待整個系統完成後測試（需固定時鐘的自動化測試）
- [x] 時段開始後不能取消（C19）
- [x] 座位被搶先時，寫入前再次檢查並拒絕（§13.5）
- [x] 剛好在時段開始那一秒預約，視為已開始（C35、C46）
