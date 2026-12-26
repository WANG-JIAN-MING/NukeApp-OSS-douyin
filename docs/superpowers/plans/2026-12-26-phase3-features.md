# Phase 3: the remaining features

> **For agentic workers:** executed inline with superpowers:executing-plans; one ledger, one review at the end.

**Goal:** every feature of `dev` works on the new architecture; none is dropped (`docs/01` section 2). Left out by decision: scripts, NukePatcher.
**Architecture:** one `@Feature` object per feature in `:feature`, its host members in `:query`, everything that acts on the account through a capability. Shared host helpers live in `:core:host`, shared feature helpers in `feature/…/common`.
**Spec:** `docs/06-query.md`, `docs/07-feature.md`, `docs/12-host-access.md`; behaviour and matching rules come from `dev` (`apps/module/src/main/kotlin/io/github/nuke/oss/app/tiktok`).

## Global constraints

- A query matches what the old one matched; only its form changes. Several steps of the old one become nested matchers or `@DependsOn`.
- Everything is off by default, except `gestures.disable_double_tap_like`.
- A hook callback never searches by name what could be a query, never blocks, never touches storage.
- Texts in three languages; Chinese and English from the old module, shortened where the new page needs it.
- Every feature has a JVM test of its decision; what only a device can show goes to `docs/testing-phase3.md`.
- Hot toggle where nothing has to be undone or the undoing is done; else the page asks for a restart.

## Review focus

1. A query that is wider or narrower than the old one.
2. Host lists changed while the host reads them; unmodifiable lists; `null` entries.
3. Views that are recycled: marks and listeners of the last item must not stay.
4. A feature that is turned off while it runs: views, listeners and timers go away.
5. Two features that hook the same method.

## Batches

Each batch: queries, features, tests, strings; then all JVM tests, `checkBoundaries checkStrings`, commit.

1. **Fixed answers and small hooks** — feed.keep_on_return, feed.keep_unavailable, feed.hide_related, playback.allow_background, playback.always_show_progress, playback.no_resume, playback.pause_at_end, video.allow_caption_copy, privacy.hide_profile_visits, privacy.hide_typing, privacy.hide_read, chat.lift_forward_limit, chat.allow_any_forward, ads.skip_drama, ads.skip_chapters, other.disable_update_checks, other.block_plugin_updates, other.block_hot_updates, other.allow_album_qr, other.open_links_directly, quality.offline_cache_count, layout.hide_avatar_follow.
2. **Lists and numbers** — layout.hide_bottom_tabs, layout.hide_top_tabs, profile.trim_tabs, profile.keep_first_tab, feed.filter, feed.trim_long_press, feed.precise_counts, layout.hide_avatar_rings, chat.hide_quick_emoji, chat.hide_top_friends, chat.show_hidden_emoji, chat.disable_effects, chat.keep_view_once, chat.custom_bubble, chat.custom_streak_days, sharing.clean_link.
3. **Playback and danmaku** — playback.custom_speed, quality.video_quality, playback.auto_play, playback.long_press_speed, playback.portrait_size, playback.progress_time, playback.long_video_notice, danmaku.block_words, danmaku.more_info, danmaku.colorful.
4. **Screen** — layout.clean_mode, layout.control_opacity, layout.hide_video_controls, layout.hide_components, layout.custom_dpi, layout.hide_status_bar, layout.transparent_bottom_bar, layout.transparent_navigation_bar, video.bottom_info, video.location_gradient, profile.cover_info, profile.author_row, feed.dislike_button, wellbeing.timed_close.
5. **Comments** — all of `feature/comment`.
6. **Chat** — message time, swipe to reply, repeat, dice, red packets, original pictures, recall (both), tab menu, voice forward.
7. **Automation** — chat.auto_streak, chat.auto_sparks, chat.auto_pet_feed.
8. **Media and sharing** — downloads, originals, comment media, avatars, copy on long press, video fields, friend groups, links in the share panel.
9. **System and mini apps** — confirm actions, notification prompts, teen mode, real-name dialogs, reward and interstitial ads, minor check, bypass of the listening filter.
10. **Raw requests page** and the first-start templates move to phase 4 (they are pages, not features).
