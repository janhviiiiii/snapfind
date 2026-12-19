import { useApp } from '../App.jsx';
import { isPhoneApp, server } from '../api.js';
import AccountPanel from '../account/AccountPanel.jsx';
import BackupPanel from '../BackupPanel.jsx';
import FoldersPanel from '../FoldersPanel.jsx';
import PhonePanel from '../PhonePanel.jsx';

const WHERE = {
  demo: 'This demo only holds made-up samples.',
  personal: "Reading and searching both happen on your computer. Nothing is sent to a cloud service. The one exception is voice search, which uses your browser's own speech service.",
  accounts: "Your files are read and kept on the computer or server that runs this SnapFind. Other people with accounts can't see them, but whoever runs the server could. Nothing is sent to any other service, except voice search, which uses your browser's own speech service.",
};

export default function Settings() {
  const { status } = useApp();
  return (
    <div className="page narrow">
      <h1>Settings</h1>
      {status.mode === 'accounts' && !status.demo && <AccountPanel />}
      {status.thisComputer && <FoldersPanel />}
      {status.thisComputer && <PhonePanel />}
      {!status.demo && !isPhoneApp && <BackupPanel />}
      {(isPhoneApp || server.token) && (
        <section className="panel">
          <h2>This device</h2>
          <p>Connected to {server.url || location.host}.</p>
          <button className="soft-button" onClick={() => { server.token = ''; if (isPhoneApp) server.url = ''; location.reload(); }}>Disconnect</button>
        </section>
      )}
      <section className="panel">
        <h2>Search tips</h2>
        <dl className="tips">
          <div><dt>payments above 500 in march</dt><dd>Finds by kind, amount and month</dd></div>
          <div><dt>bills between 1k and 3k</dt><dd>Understands ranges</dd></div>
          <div><dt>code from last week</dt><dd>Understands when</dd></div>
          <div><dt>sunscren</dt><dd>Forgives a wrong letter</dd></div>
          <div><dt>/</dt><dd>Jumps to the search box</dd></div>
        </dl>
      </section>
      <section className="panel">
        <h2>Where your files go</h2>
        <p>{WHERE[status.demo ? 'demo' : status.mode]}</p>
      </section>
    </div>
  );
}
