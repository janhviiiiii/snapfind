import { useState } from 'react';
import { DeviceMobile } from '@phosphor-icons/react';
import { useLoad } from './useLoad.js';
import { phoneCodeUrl } from './api.js';

export default function PhonePanel() {
  const { data: phone } = useLoad('/phone');
  const [which, setWhich] = useState(0); // which address the QR code shows
  return (
    <section className="panel">
      <h2><DeviceMobile size={26} />Use it on your phone</h2>
      {phone?.on ? (
        <>
          {phone.urls.length > 0 ? (
            <div className="pair">
              <img src={phoneCodeUrl(phone.urls[which])} alt={`QR code for ${phone.urls[which]}`} width="190" height="190" />
              <div>
                <p>With your phone on the same Wi-Fi, point its camera at this code and open the link. Then enter the PIN shown in the window where SnapFind is running.</p>
                <p>Or type <b>{phone.urls[which]}</b></p>
                {phone.urls.length > 1 && <button className="soft-button" onClick={() => setWhich((which + 1) % phone.urls.length)}>Doesn't open? Try another address</button>}
              </div>
            </div>
          ) : <p>This computer isn't on a network. Connect it to Wi-Fi, then reload this page.</p>}
          <p className="quiet">To keep it on your phone like an app, choose "Add to Home Screen" in the browser's menu.</p>
        </>
      ) : <p>This is off, so only this computer can see your snaps. To turn it on, open PowerShell in the SnapFind folder and run <code>.\start.ps1 -Phone</code>. It restarts SnapFind and shows a PIN and an address to open on your phone.</p>}
    </section>
  );
}
