import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { MotionConfig } from 'motion/react'
import App from './App'
import { AuthProvider } from './auth'
import { ToastProvider } from './components/Toast'
import '@fontsource-variable/jetbrains-mono'
import './fonts.css'
import './styles.css'

createRoot(document.getElementById('root')).render(
  <StrictMode>
    {/* reducedMotion="user": respeta "reducir movimiento" del sistema */}
    <MotionConfig reducedMotion="user">
      <ToastProvider>
        <AuthProvider>
          <App />
        </AuthProvider>
      </ToastProvider>
    </MotionConfig>
  </StrictMode>,
)
