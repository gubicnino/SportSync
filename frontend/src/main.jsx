import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import '@fontsource/barlow/latin-ext-400.css'
import '@fontsource/barlow/latin-400.css'
import '@fontsource/barlow/latin-ext-600.css'
import '@fontsource/barlow/latin-600.css'
import '@fontsource/barlow-condensed/latin-ext-600.css'
import '@fontsource/barlow-condensed/latin-600.css'
import './slog.css'
import App from './App.jsx'
import { AplikacijaProvider } from './Aplikacija.jsx'

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <BrowserRouter>
      <AplikacijaProvider>
        <App />
      </AplikacijaProvider>
    </BrowserRouter>
  </StrictMode>,
)
