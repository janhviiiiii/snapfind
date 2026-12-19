import { createRoot } from 'react-dom/client';
import { MotionConfig } from 'motion/react';
import '@fontsource-variable/archivo/wdth.css';
import './styles.css';
import App from './App.jsx';
import { isPhoneApp } from './api.js';

createRoot(document.getElementById('root')).render(
  <MotionConfig reducedMotion="user" transition={{ type: 'spring', stiffness: 320, damping: 32 }}>
    <App />
  </MotionConfig>,
);

if (import.meta.env.PROD && !isPhoneApp && 'serviceWorker' in navigator) navigator.serviceWorker.register('/sw.js').catch(() => {});
