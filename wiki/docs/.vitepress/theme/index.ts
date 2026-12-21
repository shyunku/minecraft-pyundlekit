import DefaultTheme from 'vitepress/theme'
import type { Theme } from 'vitepress'
import Mc from './Mc.vue'
import Recipe from './Recipe.vue'
import './custom.css'

export default {
  extends: DefaultTheme,
  enhanceApp({ app }) {
    app.component('Mc', Mc)
    app.component('Recipe', Recipe)
  },
} satisfies Theme
