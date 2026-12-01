/**
 * 【職責】TradingIocAOP（trading-app）操作手冊劇本（自動截圖＋紅框標註）。
 * 【技巧】run 只寫「使用者做什麼」；共用動作在 build-manual.mjs 的 createUi／projectUi。
 * 【概念】EOS 機制 5 同埠裁剪（最小 3 章）；真開埠後 .\docs\run-manual.ps1 重產。
 *         多模組：手冊放根目錄 docs/manual，由 trading-app 的 processResources 複製到 static/manual。
 *         本倉前台用 CDN（Bootstrap／Vue unpkg），產生手冊的機器需可上網。
 */

export const meta = {
  title: 'TradingIocAOP 操作手冊',
  subtitle: 'Spring 六大切面觀測台：日誌／耗時／例外／重試／快取／稽核（自動截圖）',
  startLabel: 'POST /api/v1/orders\n→ AOP 切面',
  prereq: [
    { item: '網址', value: 'http://localhost:8080/', note: 'Gradle `:trading-app:bootRun`（勿對 *Application 綠箭頭）' },
    { item: '網路', value: 'CDN', note: '前台載入 Bootstrap／Vue（jsdelivr／unpkg）' },
    { item: '驗證', value: 'check.ps1', note: '`checkAll` 單元＋整合不進本手冊' }
  ]
};

export const chapters = [
  { id: 'start', title: '開始：切面觀測台' },
  { id: 'aop', title: '觸發切面：下單、風控拒絕、報價快取' },
  { id: 'learn', title: '延伸：名詞小辭典' }
];

export const outcomes = [
  { key: 'order', label: '下單成功（日誌＋耗時＋稽核）', step: 'order', tone: 'ok', detail: (v) => `${v?.orderId ?? '?'}` },
  { key: 'risk', label: '風控拒絕（例外切面）', step: 'risk', tone: 'warn', detail: (v) => `${v?.ruleCode ?? '?'}` },
  { key: 'quote', label: '報價快取命中', step: 'quote', tone: 'ok', detail: (v) => `cacheHits=${v?.cacheHits ?? '?'}` }
];

export const steps = [
  {
    id: 'overview',
    chapter: 'start',
    title: '首頁全貌：左側操作、右側六大切面報表',
    shot: 'full',
    async run({ ui }) {
      await ui.open();
    },
    callouts: [
      { sel: '[data-testid="nav-glossary"]', text: '名詞小辭典' },
      { sel: '[data-testid="nav-manual"]', text: '操作手冊：開啟本截圖教學' },
      { sel: '[data-testid="btn-place-order"]', text: '送出下單' },
      { sel: '[data-testid="card-quote"]', text: '報價（示範快取切面）' },
      { sel: '[data-testid="report-metrics"]', text: '切面指標：快取命中／稽核／例外數' }
    ],
    purpose: '左邊動手觸發業務，右邊看六大切面各自記錄了什麼。',
    ops: ['開啟 http://localhost:8080/', '確認切面報表可見'],
    expect: '首頁載入；報表可能尚無資料。',
    cases: [],
    api: 'GET /api/v1/aspects/report',
    traceKey: null
  },
  {
    id: 'order',
    chapter: 'aop',
    title: '送出下單：日誌、耗時、稽核切面',
    shot: 'full',
    async run({ ui, state }) {
      state.order = await ui.placeOrder();
    },
    callouts: [
      { sel: '[data-testid="btn-place-order"]', text: '送出下單（AAPL BUY 10）' },
      { sel: '[data-testid="order-message"]', text: '下單成功訊息' },
      { sel: '[data-testid="log-box"]', text: '① Logging 日誌：方法進出紀錄' },
      { sel: '[data-testid="card-orders"]', text: '訂單列表' }
    ],
    purpose: '同一次下單會同時被 Logging、Performance、Audit 等切面攔截。',
    ops: ['保持預設 AAPL／BUY／10', '按「送出下單」', '看日誌框與訂單列表'],
    expect: (s) => `HTTP ${s.order?.http ?? 201}；訂單 ${s.order?.orderId ?? '?'}。`,
    cases: [],
    api: 'POST /api/v1/orders → 201；GET /api/v1/aspects/report',
    traceKey: null
  },
  {
    id: 'risk',
    chapter: 'aop',
    title: '觸發風控拒絕：例外切面',
    shot: 'full',
    async run({ ui, state }) {
      state.risk = await ui.triggerRisk();
    },
    callouts: [
      { sel: '[data-testid="btn-risk-reject"]', text: '觸發風控拒絕（qty=5000）' },
      { sel: '[data-testid="order-message"]', text: (s) => `拒絕訊息：ruleCode=${s.risk?.ruleCode ?? '?'}` }
    ],
    purpose: '數量過大被風控擋下，例外切面記錄 Exception 並轉成統一錯誤回應。',
    ops: ['按「觸發風控拒絕（qty=5000）」', '看黃色拒絕訊息與下方 Exception 區'],
    expect: (s) => `HTTP ${s.risk?.http ?? 422}；errorCode=${s.risk?.errorCode ?? '?'}。`,
    cases: [],
    api: 'POST /api/v1/orders → 4xx（風控拒絕）',
    traceKey: null
  },
  {
    id: 'quote',
    chapter: 'aop',
    title: '連查兩次報價：快取切面 cacheHits 增加',
    shot: 'full',
    async run({ ui, state }) {
      state.quote = await ui.queryQuoteTwice();
    },
    callouts: [
      { sel: '[data-testid="btn-quote"]', text: '查詢報價（連按兩次）' },
      { sel: '[data-testid="quote-result"]', text: '報價結果 bid／ask' },
      { sel: '[data-testid="metric-cache-hits"]', text: (s) => `Cache Hits＝${s.quote?.cacheHits ?? '?'}（第二次命中快取）` }
    ],
    purpose: '同一 symbol 第二次查詢直接走快取，Cache Hits 指標增加。',
    ops: ['報價區按「查詢」兩次', '看 Cache Hits 數字'],
    expect: (s) => `Cache Hits＝${s.quote?.cacheHits ?? '≥1'}。`,
    cases: [],
    api: 'GET /api/v1/pricing/{symbol}',
    traceKey: null
  },
  {
    id: 'glossary',
    chapter: 'learn',
    title: '名詞小辭典：IoC／AOP／切面白話對照',
    shot: 'full',
    async run({ ui }) {
      await ui.openGlossary();
    },
    callouts: [
      { sel: 'h1', text: '名詞小辭典（/docs/glossary.html）' },
      { sel: 'table', text: '本倉名詞白話表' }
    ],
    purpose: '看不懂 AOP 名詞時，回首頁右上角「名詞小辭典」。',
    ops: ['首頁點「名詞小辭典」', '對照表格白話說明'],
    expect: '顯示名詞表。',
    cases: [],
    api: 'GET /docs/glossary.html（靜態）',
    traceKey: null
  }
];
