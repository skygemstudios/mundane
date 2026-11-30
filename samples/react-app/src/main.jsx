import { StrictMode, useEffect, useState } from 'react'
import { createRoot } from 'react-dom/client'

function App() {
  const [api, setApi] = useState('…')
  useEffect(() => {
    fetch('/api/hello').then((r) => (r.ok ? r.json() : Promise.reject(r.status)))
      .then((d) => setApi(d.message)).catch(() => setApi('no backend (standalone mode)'))
  }, [])
  return (
    <main style={{ fontFamily: 'system-ui', padding: 40 }}>
      <h1>Hello from the Mundane sample React app</h1>
      <p>Backend says: {api}</p>
    </main>
  )
}

createRoot(document.getElementById('root')).render(<StrictMode><App /></StrictMode>)
