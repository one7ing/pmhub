import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import {
  Bell,
  Building2,
  FolderOpen,
  KeyRound,
  Mail,
  Phone,
  ShieldCheck,
  UserRound,
} from 'lucide-react'
import { PageHeader, Section, Button, Avatar, Tag, Field, Input, Modal, toast } from '@/ui'
import { useAuthStore } from '@/store/auth'
import { updatePwdApi } from '@/api/auth'
import { userProfileUpdateApi } from '@/api/system'
import FileCenter from '@/pages/system/FileCenter'

export default function Profile() {
  const navigate = useNavigate()
  const location = useLocation()
  const filesMode = location.pathname.startsWith('/profile/files')
  const user = useAuthStore((s) => s.user)
  const setStore = useAuthStore((s) => s.fetchInfo)
  const roles = useAuthStore((s) => s.roles)
  const [openPwd, setOpenPwd] = useState(false)
  const [pwd, setPwd] = useState({ oldPassword: '', newPassword: '', confirm: '' })
  const [saving, setSaving] = useState(false)
  const [form, setForm] = useState({
    nickName: user?.nickName || '',
    phonenumber: user?.phonenumber || '',
    email: user?.email || '',
  })

  const changePwd = async () => {
    if (!pwd.newPassword || pwd.newPassword !== pwd.confirm) return toast.warning('两次输入的新密码不一致')
    setSaving(true)
    try {
      await updatePwdApi({ oldPassword: pwd.oldPassword, newPassword: pwd.newPassword })
      toast.success('密码已更新')
      setOpenPwd(false)
      setPwd({ oldPassword: '', newPassword: '', confirm: '' })
    } catch {
      /* 已提示 */
    } finally {
      setSaving(false)
    }
  }

  const menuItems = [
    { key: 'profile', label: '个人资料', icon: UserRound, active: !filesMode, onClick: () => navigate('/profile') },
    { key: 'password', label: '修改密码', icon: KeyRound, active: false, onClick: () => setOpenPwd(true) },
    { key: 'notify', label: '消息通知', icon: Bell, active: false, onClick: () => navigate('/notify') },
    { key: 'files', label: '我的文件', icon: FolderOpen, active: filesMode, onClick: () => navigate('/profile/files') },
  ]

  return (
    <div className="mx-auto flex w-full max-w-[1500px] gap-5 px-5 py-5 sm:px-7 sm:py-6">
      {/* 个人中心左侧菜单 */}
      <aside className="hidden w-[216px] shrink-0 md:block">
        <div className="sticky top-0 rounded-[12px] border border-line-2 bg-surface-card p-3 shadow-[0_1px_2px_rgba(16,24,40,0.02)]">
          <div className="px-2 pb-3 pt-1">
            <p className="text-[12px] font-medium text-ink-3">个人中心</p>
            <div className="mt-3 flex items-center gap-2.5">
              <Avatar name={user?.nickName || '访客'} size={38} />
              <div className="min-w-0">
                <p className="truncate text-[13px] font-medium text-ink-1">{user?.nickName || '未登录'}</p>
                <p className="truncate text-[11px] text-ink-4">{roles.join('、') || user?.userName || ''}</p>
              </div>
            </div>
          </div>
          <div className="space-y-1 border-t border-line-3 pt-2">
            {menuItems.map((item) => (
              <button
                key={item.key}
                type="button"
                onClick={item.onClick}
                className={
                  'flex h-9 w-full items-center gap-2.5 rounded-[6px] px-2.5 text-left text-[13px] transition-colors duration-150 ' +
                  (item.active
                    ? 'bg-brand-50 font-semibold text-brand-500'
                    : 'text-ink-2 hover:bg-surface-hover hover:text-ink-1')
                }
              >
                <item.icon size={15} strokeWidth={1.8} className="shrink-0" />
                <span className="flex-1 truncate">{item.label}</span>
              </button>
            ))}
          </div>
        </div>
      </aside>

      {/* 右侧内容 */}
      <div className="min-w-0 flex-1">
        {filesMode ? (
          <FileCenter personal />
        ) : (
          <div>
            <PageHeader title="个人资料" description="维护个人资料与登录安全设置。" />

            <div className="mt-3 grid gap-4 lg:grid-cols-[300px_minmax(0,1fr)]">
              <div className="pm-card p-5 text-center">
                <div className="relative mx-auto w-fit">
                  <Avatar name={user?.nickName || '访客'} size={76} className="text-2xl" />
                </div>
                <h2 className="mt-3 text-lg font-medium text-ink-1">{user?.nickName || '未登录'}</h2>
                <p className="mt-0.5 font-mono text-xs text-ink-4">{user?.userName}</p>
                <div className="mt-2 flex justify-center gap-1.5">
                  {roles.map((r) => <Tag key={r} tone="primary">{r}</Tag>)}
                </div>

                <div className="mt-5 space-y-2.5 border-t border-line-3 pt-4 text-left">
                  {[
                    { icon: Building2, label: '部门', value: user?.deptName || '—' },
                    { icon: Phone, label: '手机', value: user?.phonenumber || '未绑定' },
                    { icon: Mail, label: '邮箱', value: user?.email || '未绑定' },
                  ].map((x) => (
                    <div key={x.label} className="flex items-center gap-2 text-xs text-ink-3">
                      <x.icon size={13} className="text-ink-4" />
                      <span className="w-9 text-ink-4">{x.label}</span>
                      <span className="truncate text-ink-2">{x.value}</span>
                    </div>
                  ))}
                </div>
              </div>

              <div className="space-y-3">
                <Section title="基本资料">
                  <div className="grid gap-x-6 sm:grid-cols-2">
                    <Field label="昵称" labelWidth={72}>
                      <Input value={form.nickName} onChange={(e) => setForm((f) => ({ ...f, nickName: e.target.value }))} />
                    </Field>
                    <Field label="账号" labelWidth={72}>
                      <Input defaultValue={user?.userName} disabled />
                    </Field>
                    <Field label="手机号" labelWidth={72}>
                      <Input value={form.phonenumber} onChange={(e) => setForm((f) => ({ ...f, phonenumber: e.target.value }))} />
                    </Field>
                    <Field label="邮箱" labelWidth={72}>
                      <Input value={form.email} onChange={(e) => setForm((f) => ({ ...f, email: e.target.value }))} />
                    </Field>
                    <Field label="所属部门" labelWidth={72}>
                      <Input defaultValue={user?.deptName} disabled />
                    </Field>
                    <Field label="角色" labelWidth={72}>
                      <Input defaultValue={roles.join('、')} disabled />
                    </Field>
                  </div>
                  <div className="mt-2 flex justify-end">
                    <Button
                      variant="primary"
                      loading={saving}
                      onClick={async () => {
                        setSaving(true)
                        try {
                          await userProfileUpdateApi(form)
                          await setStore()
                          toast.success('资料已保存')
                        } catch {
                          /* 请求层已提示 */
                        } finally {
                          setSaving(false)
                        }
                      }}
                    >
                      保存修改
                    </Button>
                  </div>
                </Section>

                <Section title="账号安全">
                  <div className="space-y-3">
                    {[
                      { icon: KeyRound, title: '登录密码', desc: '建议每 180 天更换一次，长度至少 8 位', action: '修改密码', onClick: () => setOpenPwd(true) },
                      { icon: ShieldCheck, title: '统一身份认证', desc: '已绑定企业统一身份，可通过统一账号单点登录', action: '已绑定', disabled: true },
                    ].map((x) => (
                      <div key={x.title} className="flex items-center gap-3 pm-card px-3.5 py-3">
                        <span className="flex h-9 w-9 items-center justify-center rounded bg-surface-subtle text-ink-3">
                          <x.icon size={16} />
                        </span>
                        <div className="min-w-0 flex-1">
                          <p className="text-sm text-ink-1">{x.title}</p>
                          <p className="mt-0.5 text-xs text-ink-4">{x.desc}</p>
                        </div>
                        <Button variant="default" size="sm" disabled={x.disabled} onClick={x.onClick}>{x.action}</Button>
                      </div>
                    ))}
                  </div>
                </Section>
              </div>
            </div>
          </div>
        )}
      </div>

      <Modal
        open={openPwd}
        onClose={() => setOpenPwd(false)}
        title="修改登录密码"
        width={440}
        footer={
          <>
            <Button onClick={() => setOpenPwd(false)}>取消</Button>
            <Button variant="primary" loading={saving} onClick={changePwd}>确认修改</Button>
          </>
        }
      >
        <Field label="当前密码" required labelWidth={84}>
          <Input type="password" value={pwd.oldPassword} onChange={(e) => setPwd((p) => ({ ...p, oldPassword: e.target.value }))} />
        </Field>
        <Field label="新密码" required labelWidth={84} hint="至少 8 位，包含字母与数字">
          <Input type="password" value={pwd.newPassword} onChange={(e) => setPwd((p) => ({ ...p, newPassword: e.target.value }))} />
        </Field>
        <Field label="确认新密码" required labelWidth={84}>
          <Input type="password" value={pwd.confirm} onChange={(e) => setPwd((p) => ({ ...p, confirm: e.target.value }))} />
        </Field>
      </Modal>
    </div>
  )
}