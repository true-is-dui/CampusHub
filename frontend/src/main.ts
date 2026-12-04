import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import './styles/theme.css'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import App from './App.vue'
import router from './router'
import { listenForSessionChanges } from './api/session'

const app = createApp(App)
app.use(createPinia())
listenForSessionChanges(() => router.replace({ path: router.currentRoute.value.fullPath, force: true }))
app.use(router)
app.use(ElementPlus, { locale: zhCn })


app.mount('#app')
