# Restoring the database from a backup

The app copies its database every time it starts, before any update to the database runs
(decision 045). Use this when the schedule data is wrong or the app won't open after an update.

## Where things are

| What | Path |
|---|---|
| Live database | `%APPDATA%\PharmaciaScheduler\pharmacy.db` |
| Backups | `%APPDATA%\PharmaciaScheduler\backups\pharmacy-YYYYMMDD-HHMMSS.db` |
| Outcome of the last backup | `%APPDATA%\PharmaciaScheduler\backups\last-backup.txt` (`OK`, `SKIPPED` or `FAILED` with the reason) |

`%APPDATA%` belongs to the Windows account that runs the app: do this from that account
(type `%APPDATA%\PharmaciaScheduler` in File Explorer's address bar).

## Steps

1. **Stop the app.** Close its window, then open Task Manager (Ctrl+Shift+Esc), find
   *Farmacia Scheduler* and click *End task*. Closing the window alone leaves it running.
2. **Pick a backup.** In `backups`, the name is the date and time the app started, e.g.
   `pharmacy-20261220-141856.db` = 20 Dec 2026, 14:18:56. Choose the last one from before the
   problem. Each backup holds the data as it was when the app started that time.
3. **Set the live database aside.** Rename `pharmacy.db` to `pharmacy.db.broken-YYYYMMDD`.
   Don't delete it: it may hold edits made after the backup.
4. **Put the backup in place.** Copy (not move) the chosen backup into
   `%APPDATA%\PharmaciaScheduler` and rename the copy to `pharmacy.db`.
5. **Start the app** and check the schedule. Starting it makes a new backup of the restored data.

## Notes

- Anything entered between the backup and the problem is not in the restored copy. The
  set-aside `pharmacy.db.broken-*` still has it, if Martim needs to recover something specific.
- Never install an older `.msi` over a newer one. The older version refuses to start on the
  newer database (decision 046); restoring a backup from before the newer version's first start
  is the only way back.
- Backups sit on the same disk as the database. Copy the `backups` folder to a USB stick or
  cloud drive from time to time until an off-PC copy exists.
