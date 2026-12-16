import DefaultTheme from 'vitepress/theme'
import type { Theme } from 'vitepress'
import Mc from './Mc.vue'
import './custom.css'

export default {
  extends: DefaultTheme,
  enhanceApp({ app }) {
    app.component('Mc', Mc)
  },
} satisfies Theme
