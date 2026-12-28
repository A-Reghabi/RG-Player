## What's Changed

- feat(audio): add M4B audiobook format support across Android, Windows, and macOS
  - scan `.m4b`, `.aac`, `.mka`, and `.webm` in SAF, folder, and MediaStore roots
  - query Android MediaStore `IS_AUDIOBOOK` and `IS_PODCAST` so M4B files are indexed
  - set explicit `audio/mp4` MIME hint and CBR seeking on Media3 ExoPlayer for M4B
  - add macOS `afconvert`/`afinfo` and desktop `ffprobe` fallbacks for M4B playback
  - fall back to `MediaMetadataRetriever` when JAudioTagger cannot parse M4B atoms
- feat(tags): strip `.m4b` extension and watermarks in metadata lookup and sanitizer
