export const demoMode = process.env.REACT_APP_DEMO === 'true' || window.location.hostname.endsWith('.github.io');
export const demoKey = 'financial-manager:demo:v1';
export function resetDemo() {
  if (window.confirm('Substituir as alterações desta demonstração pelos dados originais?')) {
    localStorage.removeItem(demoKey);
    window.location.reload();
  }
}
