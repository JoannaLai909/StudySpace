package studyspace.ui.demo;

import java.time.LocalDate;

/**
 * DEMO ONLY — 展示用的額外操作。正式版不提供，UI 只有在後端實作此介面時才顯示「DEMO」選單。
 */
public interface DemoControls {

    /**
     * 模擬某時段有一個座位釋出，並保留給第一順位候補者。
     * 正式的釋出與遞補邏輯由組員 D 實作。
     *
     * @return 給展示者看的結果說明
     */
    String simulateSeatRelease(String roomId, LocalDate date, int slotNo);
}
