/**
 * UI 令牌审计（零依赖）：
 *   npm run audit:ui          查看存量问题
 *   npm run audit:ui:write   更新基线
 *   npm run audit:ui:ci      与基线比较，新增超标时退出码 1
 *
 * 只扫描 class/JSX 中常见硬编码；头像色板、图表色、SVG 小字可作为合理例外。
 */
import { readdirSync, readFileSync, statSync, writeFileSync, existsSync } from 'node:fs'
import { join, relative, resolve } from 'node:path'

const root = 'src'
const baselinePath = resolve('scripts/ui-audit.baseline.json')
const args = new Set(process.argv.slice(2))
const hexClass = /(?:text|bg|border|fill|stroke)-\[#[0-9a-fA-F]{3,8}\]/g
const tinyFont = /text-\[(?:10|11)px\]/g
const inlineHex = /style=\{\{[^}]*#[0-9a-fA-F]{3,8}/g

function walk(dir, out = []) {
  for (const name of readdirSync(dir)) {
    const file = join(dir, name)
    const st = statSync(file)
    if (st.isDirectory()) {
      if (!['node_modules', 'dist'].includes(name)) walk(file, out)
    } else if (/\.(jsx|js)$/.test(name)) {
      out.push(file)
    }
  }
  return out
}

const reports = []
for (const file of walk(root)) {
  const source = readFileSync(file, 'utf8')
  const hex = source.match(hexClass)?.length || 0
  const tiny = source.match(tinyFont)?.length || 0
  const inline = source.match(inlineHex)?.length || 0
  if (hex || tiny || inline) {
    reports.push({ file: relative('.', file).replaceAll('\\', '/'), hex, tiny, inline })
  }
}

reports.sort((a, b) => b.hex + b.tiny + b.inline - (a.hex + a.tiny + a.inline))
const totals = reports.reduce(
  (sum, x) => ({ hex: sum.hex + x.hex, tiny: sum.tiny + x.tiny, inline: sum.inline + x.inline }),
  { hex: 0, tiny: 0, inline: 0 }
)

console.log('PMHub UI audit')
console.log('────────────────────────────────────────────')
console.log(`hardcoded color classes : ${totals.hex}`)
console.log(`sub-12px font classes   : ${totals.tiny} (badges/SVG 可保留)`)
console.log(`inline style hex        : ${totals.inline}`)
console.log('')
for (const x of reports.slice(0, 20)) {
  console.log(`${x.file}`)
  console.log(`  hex=${x.hex} tiny=${x.tiny} inlineHex=${x.inline}`)
}
if (reports.length > 20) console.log(`\n... ${reports.length - 20} more files`)

if (args.has('--write-baseline')) {
  writeFileSync(baselinePath, JSON.stringify({ updatedAt: new Date().toISOString(), ...totals }, null, 2) + '\n')
  console.log(`\nBaseline written: ${relative('.', baselinePath)}`)
}

if (args.has('--strict')) {
  if (!existsSync(baselinePath)) {
    console.error('\n[ui-audit] 缺少基线文件，请先运行 npm run audit:ui:write')
    process.exit(1)
  }
  const baseline = JSON.parse(readFileSync(baselinePath, 'utf8'))
  const violations = Object.keys(totals)
    .filter((key) => totals[key] > Number(baseline[key] || 0))
    .map((key) => `${key}: ${totals[key]} > baseline ${baseline[key]}`)

  if (violations.length) {
    console.error('\n[ui-audit] 新增 UI 硬编码超过基线：')
    violations.forEach((v) => console.error(`  - ${v}`))
    console.error('请优先使用语义令牌；若确属合理例外，运行 npm run audit:ui:write 更新基线。')
    process.exit(1)
  }
  console.log('\n[ui-audit] strict baseline check passed.')
}
