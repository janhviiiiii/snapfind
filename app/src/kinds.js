import { ChatCircleDots, CodeSimple, File, Notebook, Receipt, Table, Ticket } from '@phosphor-icons/react';

export const KINDS = {
  RECEIPT: { one: 'Receipt', many: 'Receipts', Icon: Receipt },
  TICKET: { one: 'Ticket', many: 'Tickets', Icon: Ticket },
  CHAT: { one: 'Chat', many: 'Chats', Icon: ChatCircleDots },
  CODE: { one: 'Code', many: 'Code', Icon: CodeSimple },
  NOTE: { one: 'Note', many: 'Notes', Icon: Notebook },
  TIMETABLE: { one: 'Timetable', many: 'Timetables', Icon: Table },
  OTHER: { one: 'Other', many: 'Other', Icon: File },
};

const parse = (day) => new Date(`${day}T00:00`);
const thisYear = new Date().getFullYear();
export const niceDay = (day) => {
  const d = parse(day);
  return d.toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: d.getFullYear() === thisYear ? undefined : 'numeric' });
};
export const rupees = (n) => `₹${Number(n).toLocaleString('en-IN', { maximumFractionDigits: 2 })}`;
export const monthName = (ym, style = 'long') => parse(`${ym}-01`).toLocaleDateString('en-IN', { month: style, year: style === 'long' && !ym.startsWith(String(thisYear)) ? 'numeric' : undefined });
export const daysAway = (day) => {
  const now = new Date();
  return Math.round((parse(day) - new Date(now.getFullYear(), now.getMonth(), now.getDate())) / 864e5);
};
export const niceName = (name) => {
  const s = name.replace(/\.[a-z0-9]{2,5}$/i, '').replace(/[_-]+/g, ' ');
  return s.charAt(0).toUpperCase() + s.slice(1);
};

/** Saves text or data as a file on this device. */
export function saveFile(name, type, content) {
  const a = document.createElement('a');
  a.href = URL.createObjectURL(new Blob([content], { type }));
  a.download = name;
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 1000);
}

export function calendarFile(snap) {
  const day = snap.mentionedDate.replaceAll('-', '');
  const d = parse(snap.mentionedDate);
  d.setDate(d.getDate() + 1);
  const next = `${d.getFullYear()}${String(d.getMonth() + 1).padStart(2, '0')}${String(d.getDate()).padStart(2, '0')}`;
  const title = niceName(snap.name).replace(/([\\,;])/g, '\\$1');
  saveFile(`${niceName(snap.name)}.ics`, 'text/calendar', ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//SnapFind//EN', 'BEGIN:VEVENT',
    `UID:${snap.id}@snapfind`, `DTSTAMP:${new Date().toISOString().replace(/[-:]|\.\d+/g, '')}`, `DTSTART;VALUE=DATE:${day}`, `DTEND;VALUE=DATE:${next}`,
    `SUMMARY:${title}`, 'END:VEVENT', 'END:VCALENDAR', ''].join('\r\n'));
}
