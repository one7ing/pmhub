import { cn } from '@/lib/cn'

/**
 * 实心圆形图标：纯色圆底 + 白色符号 + 灰色文案（对标 ONES「最近运行状态」）。
 * 任务中心、文件管理中心、通知发件箱、提醒中心的状态 / 类型 / 渠道标识统一走这里，
 * 替代原先浅底彩色胶囊的“荧光”观感；SVG 网格 16×16，圆 r=8，白色符号线宽 1.5~1.85。
 */
const GLYPHS = {
  /** 勾：正常 / 通过 / 已完成 */
  check: () => (
    <path
      d="M4.6 8.2 6.95 10.5 11.4 5.65"
      fill="none"
      stroke="#fff"
      strokeWidth="1.7"
      strokeLinecap="round"
      strokeLinejoin="round"
    />
  ),
  /** 叉：失败 / 驳回 / 缺失 */
  cross: () => (
    <path
      d="M5.6 5.6 10.4 10.4M10.4 5.6 5.6 10.4"
      fill="none"
      stroke="#fff"
      strokeWidth="1.7"
      strokeLinecap="round"
    />
  ),
  /** 短横：跳过 / 已取消 */
  minus: () => <path d="M4.9 8h6.2" fill="none" stroke="#fff" strokeWidth="1.8" strokeLinecap="round" />,
  /** 感叹号：需关注 / 部分成功 / 待处理 / 逾期 */
  warn: () => (
    <>
      <path d="M8 4.5v3.6" fill="none" stroke="#fff" strokeWidth="1.85" strokeLinecap="round" />
      <circle cx="8" cy="11.05" r="1.05" fill="#fff" />
    </>
  ),
  /** 圆环 + 圆点 ◎：处理中 / 进行中 */
  running: () => (
    <>
      <circle cx="8" cy="8" r="3.15" fill="none" stroke="#fff" strokeWidth="1.7" />
      <circle cx="8" cy="8" r="1.25" fill="#fff" />
    </>
  ),
  /** 时钟：排队 / 待发送 / 临期 / 审批中 */
  clock: () => (
    <>
      <circle cx="8" cy="8" r="3.55" fill="none" stroke="#fff" strokeWidth="1.5" />
      <path
        d="M8 5.7V8l1.6 1.1"
        fill="none"
        stroke="#fff"
        strokeWidth="1.5"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </>
  ),
  /** 文件夹：项目文件 */
  folder: () => (
    <path
      d="M3.6 5.1c0-.66.54-1.2 1.2-1.2h2.15c.3 0 .6.11.82.32l.86.84h2.57c.66 0 1.2.54 1.2 1.2v4.63c0 .66-.54 1.2-1.2 1.2H4.8c-.66 0-1.2-.54-1.2-1.2V5.1Z"
      fill="#fff"
    />
  ),
  /** 剪贴板打勾：申报附件 / 审批待办（内部镂空用圆底色） */
  clipboard: (bg) => (
    <>
      <rect x="4.15" y="4.35" width="7.7" height="8.4" rx="1.5" fill="#fff" />
      <rect x="6.05" y="3.05" width="3.9" height="2.5" rx="1.1" fill="#fff" />
      <circle cx="8" cy="4.3" r="0.62" fill={bg} />
      <path
        d="M6.25 8.75 7.5 10 9.95 7.35"
        fill="none"
        stroke={bg}
        strokeWidth="1.5"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </>
  ),
  /** 双层服务器：系统文件 */
  server: (bg) => (
    <>
      <rect x="3.7" y="3.95" width="8.6" height="3.15" rx="1.1" fill="#fff" />
      <rect x="3.7" y="8.9" width="8.6" height="3.15" rx="1.1" fill="#fff" />
      <circle cx="5.45" cy="5.53" r="0.62" fill={bg} />
      <circle cx="5.45" cy="10.48" r="0.62" fill={bg} />
      <path d="M7.05 5.53h3.55M7.05 10.48h3.55" stroke={bg} strokeWidth="0.9" strokeLinecap="round" />
    </>
  ),
  /** 铃铛：提醒 / 待办 */
  bell: () => (
    <>
      <path
        d="M8 3.3a3.15 3.15 0 0 0-3.15 3.15V8.5L3.95 10h8.1l-.9-1.5V6.45A3.15 3.15 0 0 0 8 3.3Z"
        fill="#fff"
      />
      <path d="M8 2.6v.9" stroke="#fff" strokeWidth="1.3" strokeLinecap="round" />
      <circle cx="8" cy="11.6" r="1.1" fill="#fff" />
    </>
  ),
  /** 文档：材料通知 / 站内日志 */
  doc: (bg) => (
    <>
      <path
        d="M5.1 3.5h3.7l2.2 2.2v6.4c0 .4-.33.7-.7.7H5.1a.7.7 0 0 1-.7-.7V4.2c0-.4.3-.7.7-.7Z"
        fill="#fff"
      />
      <path d="M6.35 8.1h3.3M6.35 10.25h2.6" stroke={bg} strokeWidth="1.15" strokeLinecap="round" />
    </>
  ),
  /** 信封：邮件 / 未读 */
  mail: (bg) => (
    <>
      <rect x="3.3" y="4.6" width="9.4" height="6.8" rx="1.5" fill="#fff" />
      <path
        d="M4.1 5.6 8 8.6l3.9-3"
        fill="none"
        stroke={bg}
        strokeWidth="1.25"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </>
  ),
  /** 对话气泡：企业微信 */
  chat: (bg) => (
    <>
      <path
        d="M5.2 3.9h5.6a1.9 1.9 0 0 1 1.9 1.9v2.6a1.9 1.9 0 0 1-1.9 1.9H7.3L4.7 12.1v-1.75A1.85 1.85 0 0 1 3.3 8.7V5.8a1.9 1.9 0 0 1 1.9-1.9Z"
        fill="#fff"
      />
      <circle cx="5.9" cy="7.15" r="0.68" fill={bg} />
      <circle cx="8" cy="7.15" r="0.68" fill={bg} />
      <circle cx="10.1" cy="7.15" r="0.68" fill={bg} />
    </>
  ),
  /** 日志本：站内日志 */
  log: (bg) => (
    <>
      <rect x="3.9" y="4.2" width="8.2" height="7.8" rx="1.4" fill="#fff" />
      <path d="M5.7 6.4h4.6M5.7 8.4h4.6M5.7 10.4h3" stroke={bg} strokeWidth="1.05" strokeLinecap="round" />
    </>
  ),
  /** 旗帜：里程碑 */
  flag: () => (
    <>
      <path d="M5.1 3.4v9.4" stroke="#fff" strokeWidth="1.55" strokeLinecap="round" />
      <path d="M5.4 3.8h5.9L9.8 6.1l1.5 2.3H5.4Z" fill="#fff" />
    </>
  ),
  /** 信息 i：系统通知 */
  info: () => (
    <>
      <circle cx="8" cy="5.15" r="1.1" fill="#fff" />
      <path d="M8 7.35v4.1" stroke="#fff" strokeWidth="1.85" strokeLinecap="round" />
    </>
  ),
}

/** 图标注册表：name → 圆底色 + 符号名（颜色语义对齐项目管理状态列） */
const ICONS = {
  check: { color: '#12a150', glyph: 'check' },
  checkGray: { color: '#98a2b3', glyph: 'check' },
  cross: { color: '#f04438', glyph: 'cross' },
  minus: { color: '#98a2b3', glyph: 'minus' },
  warn: { color: '#f5a000', glyph: 'warn' },
  warnDanger: { color: '#f04438', glyph: 'warn' },
  running: { color: '#2b7fff', glyph: 'running' },
  clockGray: { color: '#98a2b3', glyph: 'clock' },
  clockAmber: { color: '#f5a000', glyph: 'clock' },
  folder: { color: '#2b6ff2', glyph: 'folder' },
  clipboard: { color: '#f0851a', glyph: 'clipboard' },
  clipboardBlue: { color: '#2b6ff2', glyph: 'clipboard' },
  server: { color: '#5f7089', glyph: 'server' },
  bell: { color: '#2b6ff2', glyph: 'bell' },
  doc: { color: '#0e9f9f', glyph: 'doc' },
  mail: { color: '#2b6ff2', glyph: 'mail' },
  chat: { color: '#12a150', glyph: 'chat' },
  log: { color: '#5f7089', glyph: 'log' },
  flag: { color: '#0e9f9f', glyph: 'flag' },
  info: { color: '#5f7089', glyph: 'info' },
}

/** 单个实心圆形图标 */
export function CircleIcon({ name, size = 16, className }) {
  const meta = ICONS[name] || ICONS.info
  const draw = GLYPHS[meta.glyph]
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 16 16"
      aria-hidden="true"
      className={cn('shrink-0', className)}
    >
      <circle cx="8" cy="8" r="8" fill={meta.color} />
      {draw(meta.color)}
    </svg>
  )
}

/** 图标 + 文案一行：用于列表的状态 / 类型 / 渠道列 */
export function CircleLabel({ icon, size = 14, children, className }) {
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 whitespace-nowrap text-[13px] leading-5 text-ink-2',
        className
      )}
    >
      <CircleIcon name={icon} size={size} />
      <span>{children}</span>
    </span>
  )
}

export default CircleIcon