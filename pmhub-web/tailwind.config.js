/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,jsx}'],
  theme: {
    extend: {
      colors: {
        // 主色（Element Plus 蓝），取值挂到 CSS 变量，便于暗色主题覆盖
        brand: {
          50: 'var(--brand-50)',
          100: 'var(--brand-100)',
          200: 'var(--brand-200)',
          300: 'var(--brand-300)',
          400: 'var(--brand-400)',
          500: 'var(--brand-500)',
          600: 'var(--brand-600)',
          700: 'var(--brand-700)',
          800: 'var(--brand-800)',
          900: 'var(--brand-900)',
        },
        // 文字层级（0 为最强标题/父菜单用色）
        ink: {
          0: 'var(--ink-0)',
          1: 'var(--ink-1)',
          2: 'var(--ink-2)',
          3: 'var(--ink-3)',
          4: 'var(--ink-4)',
          5: 'var(--ink-5)',
        },
        // 边框层级
        line: {
          1: 'var(--line-1)',
          2: 'var(--line-2)',
          3: 'var(--line-3)',
        },
        surface: {
          hover: 'var(--surface-hover)',
          active: 'var(--surface-active)',
          header: 'var(--surface-header)',
          subtle: 'var(--surface-subtle)',
          elevated: 'var(--bg-elevated)',
          card: 'var(--bg-card)',
          page: 'var(--bg-page)',
        },
        // 语义色：实色用于按钮/圆点（保留 hex 以支持 /透明度 修饰符），
        // fg/bg/border 为浅底标签与提示条，走 CSS 变量以适配暗色。
        success: {
          DEFAULT: '#16a75a',
          fg: 'var(--success-fg)',
          bg: 'var(--success-bg)',
          border: 'var(--success-border)',
        },
        warning: {
          DEFAULT: '#ff7a1a',
          fg: 'var(--warning-fg)',
          bg: 'var(--warning-bg)',
          border: 'var(--warning-border)',
        },
        danger: {
          DEFAULT: '#ef4438',
          fg: 'var(--danger-fg)',
          bg: 'var(--danger-bg)',
          border: 'var(--danger-border)',
        },
        info: {
          DEFAULT: '#8a96a8',
          fg: 'var(--info-fg)',
          bg: 'var(--info-bg)',
          border: 'var(--info-border)',
        },
        purple: {
          DEFAULT: '#8b5cf6',
          fg: 'var(--purple-fg)',
          bg: 'var(--purple-bg)',
          border: 'var(--purple-border)',
        },
      },
      fontSize: {
        // 常规企业工具字号：12 / 13 / 14 / 15 / 16 / 20 / 24
        '2xs': ['12px', '18px'],
        xs: ['12px', '18px'],
        sm: ['13px', '20px'],
        base: ['14px', '22px'],
        md: ['14px', '22px'],
        lg: ['15px', '22px'],
        xl: ['18px', '26px'],
        '2xl': ['20px', '28px'],
        '3xl': ['24px', '32px'],
      },
      borderRadius: {
        sm: '3px',
        DEFAULT: '6px',
        md: '6px',
        lg: '6px',
        xl: '6px',
        '2xl': '8px',
      },
      boxShadow: {
        // 克制投影：仅浮层使用
        light: '0 1px 2px rgba(16, 24, 40, 0.04)',
        card: '0 1px 2px rgba(16, 24, 40, 0.04)',
        cardHover: '0 2px 6px rgba(16, 24, 40, 0.06)',
        pop: '0 4px 12px rgba(16, 24, 40, 0.10)',
        modal: '0 8px 24px rgba(16, 24, 40, 0.14)',
        drawer: '-6px 0 20px rgba(16, 24, 40, 0.10)',
      },
      zIndex: {
        sticky: '10',
        dropdown: '1000',
        drawer: '1100',
        modal: '2000',
        toast: '3000',
      },
      transitionTimingFunction: {
        standard: 'cubic-bezier(0.645, 0.045, 0.355, 1)',
        out: 'cubic-bezier(0.16, 1, 0.3, 1)',
      },
      fontFamily: {
        sans: [
          '"Noto Sans SC"',
          'Inter',
          '-apple-system',
          'BlinkMacSystemFont',
          '"Segoe UI"',
          '"PingFang SC"',
          '"Microsoft YaHei"',
          '"HarmonyOS Sans SC"',
          'sans-serif',
        ],
        num: ['"DIN Alternate"', '"Bahnschrift"', '"SF Pro Display"', 'Inter', 'sans-serif'],
      },
      keyframes: {
        fadeUp: {
          from: { opacity: '0', transform: 'translateY(6px)' },
          to: { opacity: '1', transform: 'translateY(0)' },
        },
        slideIn: {
          from: { transform: 'translateX(100%)' },
          to: { transform: 'translateX(0)' },
        },
        modalIn: {
          from: { opacity: '0', transform: 'translateY(8px) scale(0.97)' },
          to: { opacity: '1', transform: 'translateY(0) scale(1)' },
        },
        overlayIn: {
          from: { opacity: '0' },
          to: { opacity: '1' },
        },
        toastIn: {
          from: { opacity: '0', transform: 'translateY(-10px) scale(0.98)' },
          to: { opacity: '1', transform: 'translateY(0) scale(1)' },
        },
        shimmer: {
          '100%': { transform: 'translateX(100%)' },
        },
      },
      animation: {
        fadeUp: 'fadeUp .2s cubic-bezier(0.645, 0.045, 0.355, 1)',
        slideIn: 'slideIn .24s cubic-bezier(0.16, 1, 0.3, 1)',
        modalIn: 'modalIn .22s cubic-bezier(0.16, 1, 0.3, 1)',
        overlayIn: 'overlayIn .2s ease-out',
        toastIn: 'toastIn .24s cubic-bezier(0.16, 1, 0.3, 1)',
        shimmer: 'shimmer 1.4s infinite',
      },
    },
  },
  plugins: [],
}
