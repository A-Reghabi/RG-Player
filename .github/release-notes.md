## What's Changed

- feat(tags): rename audio files to standard `Artist - Title.ext` when writing metadata
  - format featured artists as `Primary Artist - Title (feat. Guest).ext` without duplicates
  - normalize multi-artist collaborations (`A & B`, `A, B & C`) while preserving band names (`Earth, Wind & Fire`, `AC-DC`)
  - sanitize OS-forbidden characters, cap UTF-8 byte length for Persian/Unicode names, and disambiguate collisions (`(2)`) safely
  - support safe renaming on Desktop (including Windows case-only renames) and Android (SAF `DocumentsContract.renameDocument`, direct files, and MediaStore `DISPLAY_NAME`)
  - keep embedded tags separate and update database URI, filename, and queue metadata in place so playlists and lyrics stay intact
  - add live filename preview and rename toggle in single-track and batch metadata fixers
