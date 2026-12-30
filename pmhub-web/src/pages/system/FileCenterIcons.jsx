/**
 * 文件管理中心专用图标库：
 * SVG symbol 用于界面图标，文件类型图标使用 vscode-icons 真实图标资源。
 */

export function FileCenterSprite() {
  return (
    <svg style={{ position: 'absolute', width: 0, height: 0, overflow: 'hidden' }} aria-hidden="true">
      <defs>
        <linearGradient id="fcCloudGrad" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#4aa4ff" />
          <stop offset="55%" stopColor="#1f78ff" />
          <stop offset="100%" stopColor="#1661f0" />
        </linearGradient>
      </defs>
      <symbol id="fc-i-home" viewBox="0 0 24 24"><path d="M3.5 10.8 12 3.8l8.5 7v8.1a1.3 1.3 0 0 1-1.3 1.3H4.8a1.3 1.3 0 0 1-1.3-1.3v-8.1Z" /><path d="M9.5 20.2v-6.3h5v6.3" /></symbol>
      <symbol id="fc-i-briefcase" viewBox="0 0 24 24"><rect x="3" y="7.2" width="18" height="13" rx="2" /><path d="M8.5 7.2V5.4A1.4 1.4 0 0 1 9.9 4h4.2a1.4 1.4 0 0 1 1.4 1.4v1.8M3 12.2h18M10.3 12.2v2h3.4v-2" /></symbol>
      <symbol id="fc-i-flask" viewBox="0 0 24 24"><path d="M9 3.5h6M10 3.5v5.2l-5.2 9a1.6 1.6 0 0 0 1.4 2.3h11.6a1.6 1.6 0 0 0 1.4-2.3l-5.2-9V3.5" /><path d="M7.2 15.5h9.6" /></symbol>
      <symbol id="fc-i-clipboard" viewBox="0 0 24 24"><rect x="5" y="4.5" width="14" height="16" rx="2" /><path d="M9 4.5V3.2h6v1.3M8.5 9h7M8.5 12.5h7M8.5 16h4.5" /></symbol>
      <symbol id="fc-i-bell" viewBox="0 0 24 24"><path d="M6.2 16.5h11.6c-1.3-1.5-1.8-3-1.8-5.5a4 4 0 0 0-8 0c0 2.5-.5 4-1.8 5.5Z" /><path d="M10 19.2a2.2 2.2 0 0 0 4 0M12 4v2.6" /></symbol>
      <symbol id="fc-i-target" viewBox="0 0 24 24"><circle cx="12" cy="12" r="8.2" /><circle cx="12" cy="12" r="4.5" /><circle cx="12" cy="12" r="1.2" fill="currentColor" stroke="none" /></symbol>
      <symbol id="fc-i-gear" viewBox="0 0 24 24"><circle cx="12" cy="12" r="3" /><path d="M19.3 13.5a7.7 7.7 0 0 0 0-3l1.7-1.3-1.8-3.1-2 .8a7.4 7.4 0 0 0-2.6-1.5L14.3 3h-4.6l-.3 2.4A7.4 7.4 0 0 0 6.8 6.9l-2-.8-1.8 3.1L4.7 10.5a7.7 7.7 0 0 0 0 3L3 14.8l1.8 3.1 2-.8a7.4 7.4 0 0 0 2.6 1.5l.3 2.4h4.6l.3-2.4a7.4 7.4 0 0 0 2.6-1.5l2 .8 1.8-3.1-1.7-1.3Z" /></symbol>
      <symbol id="fc-i-chevron-down" viewBox="0 0 24 24"><path d="m6 9 6 6 6-6" /></symbol>
      <symbol id="fc-i-chevron-up" viewBox="0 0 24 24"><path d="m6 15 6-6 6 6" /></symbol>
      <symbol id="fc-i-chevron-left" viewBox="0 0 24 24"><path d="m15 6-6 6 6 6" /></symbol>
      <symbol id="fc-i-chevron-right" viewBox="0 0 24 24"><path d="m9 6 6 6-6 6" /></symbol>
      <symbol id="fc-i-folder" viewBox="0 0 24 24"><path d="M3.5 7.2a1.8 1.8 0 0 1 1.8-1.8h4.1l2 2.2h7.3a1.8 1.8 0 0 1 1.8 1.8v8.2a1.8 1.8 0 0 1-1.8 1.8H5.3a1.8 1.8 0 0 1-1.8-1.8V7.2Z" /></symbol>
      <symbol id="fc-i-search" viewBox="0 0 24 24"><circle cx="10.8" cy="10.8" r="6.3" /><path d="m15.5 15.5 4.4 4.4" /></symbol>
      <symbol id="fc-i-refresh" viewBox="0 0 24 24"><path d="M20 7.5v4.2h-4.2M4 16.5v-4.2h4.2" /><path d="M6.3 9.4a6.4 6.4 0 0 1 10.6-2l3.1 3.1M17.7 14.6a6.4 6.4 0 0 1-10.6 2l-3.1-3.1" /></symbol>
      <symbol id="fc-i-calendar" viewBox="0 0 24 24"><rect x="4" y="5.5" width="16" height="15" rx="2" /><path d="M8 3.5v4M16 3.5v4M4 10h16" /></symbol>
      <symbol id="fc-i-doc" viewBox="0 0 24 24"><path d="M7 3.5h7.2l3.8 3.8v13.2H7z" /><path d="M14.2 3.5v3.8H18M9.7 12h5M9.7 15.3h5" /></symbol>
      <symbol id="fc-i-doc-fill" viewBox="0 0 24 24"><path d="M6.5 3.5h7.4l4 4v13H6.5z" fill="currentColor" stroke="none" /><path d="M13.8 3.8v3.7H17.5" fill="none" stroke="#fff" strokeWidth="1.6" /><path d="M9.3 12.3h5.4M9.3 15.4h4.2" fill="none" stroke="#fff" strokeWidth="1.7" strokeLinecap="round" /></symbol>
      <symbol id="fc-i-server" viewBox="0 0 24 24"><rect x="4" y="4.5" width="16" height="6.2" rx="1.8" /><rect x="4" y="13.3" width="16" height="6.2" rx="1.8" /><path d="M7 7.6h.1M7 16.4h.1M10.5 7.6H17M10.5 16.4H17" /></symbol>
      <symbol id="fc-i-database" viewBox="0 0 24 24"><ellipse cx="12" cy="5.8" rx="7.2" ry="2.8" /><path d="M4.8 5.8v6.2c0 1.6 3.2 2.9 7.2 2.9s7.2-1.3 7.2-2.9V5.8M4.8 12v6.2c0 1.6 3.2 2.9 7.2 2.9s7.2-1.3 7.2-2.9V12" /></symbol>
      <symbol id="fc-i-mail" viewBox="0 0 24 24"><rect x="3.5" y="5.5" width="17" height="13" rx="2" /><path d="m4.5 7 7.5 6 7.5-6" /></symbol>
      <symbol id="fc-i-paperclip" viewBox="0 0 24 24"><path d="m8.2 12.8 5.6-5.6a3.2 3.2 0 0 1 4.5 4.5l-7.2 7.2a5 5 0 0 1-7.1-7.1l6.8-6.8" fill="none" stroke="currentColor" strokeWidth="2.1" /></symbol>
      <symbol id="fc-i-arrow-right" viewBox="0 0 24 24"><path d="M4.5 12h15M13.5 6l6 6-6 6" /></symbol>
      <symbol id="fc-i-x" viewBox="0 0 24 24"><path d="M6 6l12 12M18 6 6 18" /></symbol>
      <symbol id="fc-i-download" viewBox="0 0 24 24"><path d="M12 4.5v10M7.8 10.6 12 14.8l4.2-4.2M5 19.2h14" /></symbol>
      <symbol id="fc-i-copy" viewBox="0 0 24 24"><rect x="8" y="8" width="11.5" height="11.5" rx="2" /><path d="M16 8V6.2A1.7 1.7 0 0 0 14.3 4.5H6.2A1.7 1.7 0 0 0 4.5 6.2v8.1A1.7 1.7 0 0 0 6.2 16H8" /></symbol>
      <symbol id="fc-i-layers" viewBox="0 0 24 24"><path d="m12 3.8 8.5 4.4L12 12.6 3.5 8.2 12 3.8ZM4 12.4l8 4.2 8-4.2M4 16.4l8 4.2 8-4.2" /></symbol>
    </svg>
  )
}

export function FcIcon({ name, className }) {
  return (
    <svg className={className || 'fc-icon'}>
      <use href={`#fc-i-${name}`} />
    </svg>
  )
}

const EXT_ICON = {
  pdf: 'file-type-pdf2',
  doc: 'file-type-word',
  docx: 'file-type-word',
  wps: 'file-type-word',
  rtf: 'file-type-word',
  txt: 'file-type-text',
  md: 'file-type-markdown',
  xls: 'file-type-excel',
  xlsx: 'file-type-excel',
  csv: 'file-type-excel',
  ppt: 'file-type-powerpoint',
  pptx: 'file-type-powerpoint',
  png: 'file-type-image',
  jpg: 'file-type-image',
  jpeg: 'file-type-image',
  gif: 'file-type-image',
  webp: 'file-type-image',
  bmp: 'file-type-image',
  svg: 'file-type-image',
  zip: 'file-type-zip',
  rar: 'file-type-zip',
  '7z': 'file-type-zip',
  tar: 'file-type-zip',
  gz: 'file-type-zip',
  js: 'file-type-js',
  jsx: 'file-type-reactjs',
  ts: 'file-type-typescript',
  tsx: 'file-type-reactts',
  vue: 'file-type-vue',
  java: 'file-type-java',
  py: 'file-type-python',
  html: 'file-type-html',
  htm: 'file-type-html',
  css: 'file-type-css',
  json: 'file-type-json',
  xml: 'file-type-xml',
  yaml: 'file-type-yaml',
  yml: 'file-type-yaml',
  sql: 'file-type-sql',
  sh: 'file-type-shell',
  bat: 'file-type-shell',
  go: 'file-type-go',
  rs: 'file-type-rust',
  php: 'file-type-php',
  cs: 'file-type-csharp',
  mp4: 'file-type-video',
  mov: 'file-type-video',
  avi: 'file-type-video',
  mkv: 'file-type-video',
  webm: 'file-type-video',
  mp3: 'file-type-audio',
  wav: 'file-type-audio',
  flac: 'file-type-audio',
  m4a: 'file-type-audio',
  ogg: 'file-type-audio',
}

export function extOf(file) {
  if (file?.extension) return String(file.extension).toLowerCase().replace(/^\./, '')
  const name = file?.fileName || ''
  const i = name.lastIndexOf('.')
  return i >= 0 ? name.slice(i + 1).toLowerCase() : ''
}

/** 按文件扩展名展示真实文件类型品牌图标（vscode-icons 资源，存放于 public/file-icons） */
export function FcFileIcon({ file }) {
  const ext = extOf(file)
  const icon = EXT_ICON[ext] || 'default-file'

  return (
    <span className="fc-file-icon" title={ext ? `.${ext}` : undefined}>
      <img src={`/file-icons/${icon}.svg`} alt="" draggable="false" />
    </span>
  )
}