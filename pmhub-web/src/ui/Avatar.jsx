import { cn } from '@/lib/cn'

const COLORS = [
  'bg-[#6F4FE0]',
  'bg-[#0064FF]',
  'bg-[#0F9B84]',
  'bg-[#D9822B]',
  'bg-[#D9534F]',
  'bg-[#8E5BD8]',
  'bg-[#2D8BE0]',
  'bg-[#199A53]',
]

function hash(name = '') {
  let h = 0
  for (let i = 0; i < name.length; i++) h = (h * 31 + name.charCodeAt(i)) % 997
  return h
}

/** 头像：统一使用默认首字圆形头像，不展示/上传真实图片头像 */
export default function Avatar({ name = '', size = 24, className, square, ring }) {
  const initial =
    size >= 32
      ? /[\u4e00-\u9fa5]/.test(name)
        ? name.slice(-2)
        : name.slice(0, 1).toUpperCase()
      : name.slice(0, 1).toUpperCase()
  const bg = COLORS[hash(name) % COLORS.length]

  return (
    <span
      className={cn(
        'inline-flex shrink-0 select-none items-center justify-center overflow-hidden font-medium leading-none text-white',
        square ? 'rounded' : 'rounded-full',
        ring && 'ring-2 ring-surface-card',
        className
      )}
      style={{ width: size, height: size, fontSize: Math.max(10, size * 0.42) }}
      title={name}
    >
      <span className={cn('flex h-full w-full items-center justify-center', bg)}>{initial}</span>
    </span>
  )
}

export function AvatarGroup({ users = [], size = 24, max = 4 }) {
  const shown = users.slice(0, max)
  const rest = users.length - shown.length
  return (
    <span className="flex items-center">
      {shown.map((u, i) => (
        <span key={u.userId ?? u.name ?? i} className={i ? '-ml-1.5' : ''}>
          <Avatar name={u.name || u.nickName} size={size} ring />
        </span>
      ))}
      {rest > 0 && (
        <span
          className="ring-2 ring-surface-card -ml-1.5 inline-flex items-center justify-center rounded-full bg-line-1 text-ink-3"
          style={{ width: size, height: size, fontSize: Math.max(9, size * 0.4) }}
        >
          +{rest}
        </span>
      )}
    </span>
  )
}
