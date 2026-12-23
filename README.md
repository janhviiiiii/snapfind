# SnapFind

Find any screenshot, receipt, photo or PDF by the words inside it.

SnapFind reads your screenshots, photos, PDFs and text files, then lets you search them the way you'd ask a friend: "payments above 500 in march", "null pointer", "hostel wifi password". It runs on your own computer, so private screenshots stay there. It can also run with accounts, where everyone who signs up gets a private library.

**Try it:** [snapfind-j.vercel.app](https://snapfind-j.vercel.app). The server behind it is on a free host, so if it has been asleep, the first search can take a minute or two.

## Start it

In PowerShell, from this folder:

```powershell
.\start.ps1           # only this computer
.\start.ps1 -Phone    # phones on your Wi-Fi too, with a PIN
.\start.ps1 -Demo     # made-up samples only
.\start.ps1 -Accounts # sign up and login, each person with their own library
.\start.ps1 -Online   # accounts, on a public link from this computer
.\start.ps1 -Rebuild  # after changing the code
```

Or double-click one of the `Start ....cmd` files in this folder. Keep the window it opens, since closing it stops SnapFind. The label under the logo says which mode is running.

It opens http://localhost:8080. If PowerShell refuses to run scripts, use `powershell -ExecutionPolicy Bypass -File .\start.ps1`.

Needs JDK 21, Maven and Node. The script looks for the first two in `D:\DevTools`, then falls back to `JAVA_HOME` and `mvn`.

## Two modes

| | Personal (the default) | Accounts |
|---|---|---|
| For | One person and their own devices | Several people sharing one SnapFind |
| Getting in | Freely on this computer, with a PIN from a phone | Email and password |
| Library | One | One each, in a database of its own |
| Demo | Separate, with `-Demo` | Built in. Anyone can switch to it and back |
| Watched folders | Yes | No, since they give access to the disk |
| Data folder | `data` | `data-accounts` |

The two never mix. Each mode refuses to start on the other's data folder.

With accounts, nobody shares a database:

```
data-accounts/
  db/            accounts and logins only
  people/{id}/   one folder per person: their own database, files and search index
  demo/          the made-up samples
```

Opening a database needs someone to open it for, and that comes from the login. A query that forgets to say whose snaps it wants still only reaches that one person's. Deleting an account deletes its folder. Data from older versions, where everyone shared one database, is moved over at the first start.

**The demo in accounts mode:** choose "Try the demo" on the login page, or use the My library / Demo switch at the top of every page. It's read-only, and nothing in it can reach a real library.

## What it does

- **Reads** English and Hindi text from images and scanned PDFs, including dark mode screenshots. Hindi bills give their amount and date too, and you can search in Hindi
- **Understands searches** with amounts, ranges, months, dates and kinds, and forgives a wrong letter
- **Highlights** the matching words on the picture itself
- **Sorts** snaps into receipts, tickets, chats, code, notes and timetables, and says why
- **Adds up** receipts by month, with a file for Excel and a monthly budget
- **Reads QR codes** inside pictures, and shows one to connect your phone
- **Backs up** everything to one file, and restores from it
- **Changes many at once**: star, tag, bin, or save several as one PDF
- **Lists dates** found in tickets and bookings, with a calendar file for each
- **Hides** snaps that look like they hold a card, Aadhaar or PAN number, or a password
- **Finds lookalikes**, and skips exact copies
- **Watches folders**, so new screenshots are added on their own
- Tags, notes, stars, trash with undo, drag and drop, paste, camera, voice search, light and dark colours

## How it works

```
file -> FileReader (Tesseract OCR, PDFBox) -> text + position of every word
     -> Classifier (what is it?) and Extractor (amount, date, links, private numbers)
     -> H2 database + Lucene index

search -> QuestionParser ("above 500" becomes a filter) -> SnapIndex (Lucene) -> results
```

Each file is read twice. A quick read in English makes it searchable, and once nothing new has been added for 30 seconds, a full read adds Hindi and headings on coloured bands. Set `SNAPFIND_FULL_READ_AFTER` to change the wait.

| Folder | What's in it |
|---|---|
| `server/.../read` | Turning files into text |
| `server/.../understand` | Kinds, amounts, dates, and plain-language searches |
| `server/.../search` | The Lucene index and match highlighting |
| `server/.../add` | Importing, watched folders, sample pictures |
| `server/.../export` | Backups and PDFs |
| `server/.../snap` | What gets stored |
| `server/.../store` | Opens the right person's database and folder, and no other |
| `server/.../library` | One person's snaps. Every page goes through here, so none can reach someone else's |
| `server/.../web` | The API both modes share |
| `server/.../personal` | Personal mode: the PIN, phone pairing, watched folders |
| `server/.../cloud` | Encrypted copies of accounts and libraries in cloud storage |
| `server/.../account` | Accounts mode: joining, logging in, recovery, limits |
| `server/.../security` | Accounts mode: which requests are let in, and the safety headers |
| `app/src/account` | The login and account screens |
| `app/src` | The React app, shared by web, Android and iOS |
| `tessdata` | Language data for Tesseract |

Run the tests with `mvn test` inside `server`. They draw sample screenshots, read them with real OCR and search them. `AccountsTest` checks that two people can't reach each other's things, `CloudTest` covers cloud storage, and `StructureTest` stops the parts above from using each other in ways they shouldn't.

## On a phone

**Browser (Android and iPhone):** run `.\start.ps1 -Phone`, open the address it shows, enter the PIN, then use "Add to Home Screen".

**Android app:** in `app`, run `npm run android`, then open `app/android` in Android Studio, or run `gradlew assembleDebug` there. It adds SnapFind to Android's Share menu for pictures and PDFs.

**iPhone app:** Apple only allows this on a Mac. There, run `npm install` and `npm run ios` in `app`, then open `app/ios/App/App.xcodeproj` in Xcode.

The phone apps are the screen, and your computer does the reading and searching, so it has to be on and on the same Wi-Fi. That connection isn't encrypted, so use `-Phone` on your home Wi-Fi and not on public networks.

## Putting a demo online

The `Dockerfile` runs the read-only demo with made-up samples. Deploy it to any host that runs Docker, such as Render.

The samples are read while the image is built, so the demo opens with them ready, and the build stops if reading doesn't work. They are redrawn once they are a week old, to keep their dates current. The memory settings suit a host with 512 MB. To use your own library in Docker, raise them by setting `JAVA_TOOL_OPTIONS`.

To put the screen on Vercel as well: change the `destination` in `app/vercel.json` to your Docker host's address, then import the repo and set the root directory to `app`. Vercel passes `/api` on to that host, so `VITE_API_URL` isn't needed. For the demo, also set `SNAPFIND_ORIGINS` on the Docker host to your Vercel address.

Don't turn the demo off on a public server in personal mode. Every visitor would share one library behind one PIN. Use accounts instead.

## Online from your own computer

`.\start.ps1 -Online` puts accounts mode on a public https link, through a [Cloudflare quick tunnel](https://developers.cloudflare.com/tunnel/get-started/quick-tunnels/). It needs `cloudflared.exe` in `D:\DevTools\cloudflared`, and no Cloudflare account. It shows the link and the invite code people need to sign up. Both are also saved in `data-accounts`, as `link.txt` and `invite.txt`.

- The link works while the window is open and the computer is awake, and it changes each time. Cloudflare gives no uptime promise for these links, so use a web host for anything permanent.
- Files stay on your computer, but traffic passes through Cloudflare.
- Up to 20 people can join. The personal library is never put online.

## Accounts online

Use a host that gives you https and a disk that survives restarts. Mount the disk at `/srv/accounts` and set:

| Setting | Value |
|---|---|
| `SNAPFIND_DEMO` | `false` |
| `SNAPFIND_MODE` | `accounts` |
| `SNAPFIND_DATA` | `/srv/accounts` |
| `SNAPFIND_FORWARDED` | `native`, only if the host adds https for you, as most do. Leave it out otherwise, because it trusts what the host says about each visitor |
| `SNAPFIND_INVITE` | A code new people must enter. Without one, anyone who finds the address can join |
| `SNAPFIND_SIGNUP` | `false` to stop new people joining |
| `SNAPFIND_QUOTA_MB` | Space for each person, 500 by default |
| `SNAPFIND_MAX_SNAPS`, `SNAPFIND_MAX_ACCOUNTS` | 5000 files each and 100 people by default |
| `JAVA_TOOL_OPTIONS` | More memory than the demo needs, such as `-Xmx1g` |

Everything, including the search index, is in that one folder. Back it up yourself: each person can only back up their own library.

### How accounts are protected

- Passwords are stored as bcrypt hashes. Short, common and easily guessed ones are turned away.
- Accounts only work over https, or on the computer itself.
- Too many wrong passwords or codes means a wait. Logins count per address, so a stranger can't easily lock you out.
- The login cookie can't be read by scripts or used by other websites. Logins end after 14 days without a visit, or 30 days at most.
- A new password logs out every other device. You can also log out everywhere.
- A one-time recovery code replaces "forgot password" emails, so SnapFind needs no email service. Only its hash is stored.
- Deleting an account deletes its files, snaps and logins.
- Uploads are judged by what's in them, not their name. Backups are checked before anything in them is used.

### What it doesn't do

- Files aren't encrypted on the server, so whoever runs it can open them. Tell the people who join.
- Email addresses aren't verified, and signing up with one that's taken says so.
- There's no two-step login.
- Login limits are kept in memory, so they start again when the server restarts. Run one copy of the server, not several.
- The Android app only works with personal mode. With accounts, use the phone's browser and "Add to Home Screen".

## Accounts on free hosts

Free web hosts wipe their disk whenever they sleep or restart. With cloud storage on, SnapFind copies every change to storage that speaks S3, such as Backblaze B2, and brings each library back when its owner returns.

1. Make a **private** bucket, and a key that can only reach that bucket. Set the bucket to keep only the last version of each file.
2. On the Java host (Render), set `SNAPFIND_MODE=accounts`, `SNAPFIND_DEMO=false`, `SNAPFIND_DATA=/srv/accounts`, `SNAPFIND_FORWARDED=native`, `SNAPFIND_REDRAW_DEMO=false`, an invite code in `SNAPFIND_INVITE`, and small limits such as `SNAPFIND_QUOTA_MB=100` and `SNAPFIND_MAX_ACCOUNTS=20`.
3. Add the storage:

| Setting | Value |
|---|---|
| `SNAPFIND_CLOUD` | `true` |
| `SNAPFIND_CLOUD_ENDPOINT` | Such as `https://s3.us-east-005.backblazeb2.com` |
| `SNAPFIND_CLOUD_BUCKET` | The bucket's name |
| `SNAPFIND_CLOUD_KEY_ID`, `SNAPFIND_CLOUD_KEY` | The key |
| `SNAPFIND_CLOUD_SECRET` | At least 32 random characters. Everything is encrypted with it, so keep a copy somewhere safe. **Without it, nothing can be opened again** |
| `SNAPFIND_CLOUD_REGION` | Only if it isn't in the address |

4. To use Vercel for the screen, set it up as in [Putting a demo online](#putting-a-demo-online). Because it passes `/api` on to the Java host, the login cookie stays on one address.
5. Check it: `/api/status` on the Java host should say `"mode":"accounts"`. If it says `"personal"`, the settings above haven't been applied.

Free hosts also sleep after 15 minutes without visitors, and take a minute or two to wake. To keep the server awake, have a free service such as [cron-job.org](https://cron-job.org) visit `/api/status` on the Java host every 10 minutes. GitHub's own schedule often runs late, so it can't be relied on for this. `.github/workflows/keep-awake.yml` wakes the server when you run it by hand from the Actions tab. Change the address in it if your server has another. Render's free hours only just cover one server running all month.

How it behaves:

- Changes are saved about a second after they happen, and again before SnapFind stops. A crash in between can lose the last moments.
- If storage can't be reached, SnapFind refuses to open a library instead of starting an empty one.
- Run one copy of the server. Two would overwrite each other.
- Everyone who comes through Vercel can share one address, so the limit on wrong passwords is shared too.

## Known limits

- Tesseract doesn't know the ₹ sign. SnapFind corrects its usual misreadings, so a real price in £ or ¥ will show as ₹.
- SnapFind finds words, not objects. A photo with no writing in it can only be found by its name, tags or note.
- Handwriting is mostly not readable, and HEIC photos aren't supported. iPhone screenshots are PNG, so they work.
- Kinds are picked by rules, not a trained model. You can correct any of them.
- Private snaps are blurred on screen, not encrypted on disk. Backups aren't encrypted either.
