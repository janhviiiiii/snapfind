const MODES = { demo: 'Demo', personal: 'Personal', accounts: 'Accounts' };

/** The name, with which kind of SnapFind this is underneath. */
export default function Logo({ status }) {
  const mode = MODES[status.demo ? 'demo' : status.mode];
  return (
    <>
      <img src="/icon.svg" alt="" width="34" height="34" />
      <span className="logo-words"><span className="logo-name">SnapFind</span>{mode && <small>{mode}</small>}</span>
    </>
  );
}
