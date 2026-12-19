import { useEffect, useState } from 'react';

interface InstallEvent extends Event {
  prompt(): Promise<void>;
  userChoice: Promise<{ outcome: string }>;
}

let available: InstallEvent | null = null;
window.addEventListener('beforeinstallprompt', event => {
  event.preventDefault();
  available = event as InstallEvent;
  window.dispatchEvent(new Event('finance-install'));
});

if ('serviceWorker' in navigator) {
  const base = process.env.PUBLIC_URL || '';
  const bundle = document.querySelector<HTMLScriptElement>('script[src*="/static/js/main."]');
  const version = process.env.NODE_ENV === 'production' ? bundle?.src.split('/').pop() : 'dev';
  navigator.serviceWorker.register(base + '/sw.js?v=' + version, {scope:base+'/'})
    .catch(() => console.warn('Instalação offline indisponível.'));
}

export default function InstallApp() {
  const [ready,setReady] = useState(!!available);
  useEffect(() => {
    const update = () => setReady(!!available);
    const installed = () => { available=null; update(); };
    window.addEventListener('finance-install',update);
    window.addEventListener('appinstalled',installed);
    update();
    return () => {
      window.removeEventListener('finance-install',update);
      window.removeEventListener('appinstalled',installed);
    };
  },[]);
  if (!ready) return null;
  return <button type="button" className="importButton" onClick={async () => {
    const event = available;
    if (!event) return;
    available=null;
    setReady(false);
    await event.prompt();
    await event.userChoice;
  }}>Instalar App</button>;
}
