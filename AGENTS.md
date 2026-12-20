# Pixeldust contributor instructions

## Work in scope

- Read README.md and CONTRIBUTING.md first. Check the current branch and worktree. Preserve unrelated work.
- Work on the requested milestone. Android comes first, then Studio and the landing site. Keep their builds and releases independent.
- Keep the launcher native in apps/launcher. Use the Gradle wrapper. Use pnpm for web packages. Keep portable theme examples in packages/theme-contract.
- Adapt to the displays Android reports at runtime. Preserve access to settings on one display. Keep the launcher offline-capable. Do not mix library data or runner choices into themes.
- Keep the public checkout self-contained. Never commit signing material, private research, credentials, personal data or device identifiers.

## Verify and document

- Run make check at the root before handing off changes. Add focused regression tests. For UI work, test single and dual displays in the emulator before testing a physical device.
- Use make run for the named emulator. Always select a device explicitly. Do not change the default Home app, install on hardware or publish a release without the owner's authorization.
- Record revision, environment, commands, results and any checks still pending. Test each milestone on the Thor. Test input routing early in M1 as well. A client opening does not prove a specific game started.
- When the maintainer's local documentation workspace is available, update the affected progress cards and dated implementation log as decisions, work and tests change. Follow that site's README, rebuild it and check the rendered pages. Keep these records local. External contributors can provide evidence in the pull request.
- Move tasks through Draft, Planned, In progress, Testing and Done. Keep required outstanding tests in Testing. Move failures back to In progress with reproduction steps.
- Require explicit release approval for the exact signed artifact. Never expose signing credentials to pull request jobs.
