<!-- Thanks. One or two sentences on what this changes and the TV it was tried on is plenty. -->

**Tested on:** <!-- model, Android version -->

### If this adds or changes a TV list
- [ ] `examples/<brand>-<model>/debloat.txt`, header with model, Android version and firmware build
- [ ] Only packages I actually disabled and lived with; anything I had to re-enable is noted
- [ ] `examples/<brand>-<model>/tv.json` with the TV, OS, brand and notes; nothing changed outside my folder (the README tables are generated from it)
- [ ] Nothing in the list uninstalls

### If this touches the launcher (`tvos/`)
- [ ] Verified on a real TV, screenshot attached
- [ ] D-pad checked from every edge (Up, Down, Left, Right)
- [ ] No network, no background service, no new permission
- [ ] Anything TV-specific is a `config.json` key, off by default, not in code
- [ ] `./gradlew --no-daemon testReleaseUnitTest lintRelease assembleRelease` passes in `tvos/`
