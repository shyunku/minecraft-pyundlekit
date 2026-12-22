import DefaultTheme from 'vitepress/theme'
import type { Theme } from 'vitepress'
import Mc from './Mc.vue'
import Recipe from './Recipe.vue'
import DexSlot from './DexSlot.vue'
import './custom.css'
import './dex.css'

export default {
  extends: DefaultTheme,
  enhanceApp({ app }) {
    app.component('Mc', Mc)
    app.component('Recipe', Recipe)
    app.component('DexSlot', DexSlot)
  },
} satisfies Theme
