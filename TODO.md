# Aperture roadmap

## Runtime and Android

- [ ] Automate compiler seed regeneration during development when
  `compiler.mini` changes. Verify the generated `compiler.amb` before use.
- [ ] Design an Android-specific component API for A Mini applications.
  Document component lifecycle and how it relates to the existing GUI calls.
- [ ] Evaluate migrating the host UI and native component adapter to Jetpack
  Compose. Preserve existing A Mini GUI behavior during the migration.
- [ ] Measure app startup and compilation time on devices. Explore caching
  compiled bytecode and invalidating it when source or compiler versions change.

## App library

- [ ] Add app export for source files and modules. Decide on a portable bundle
  format and document the import/export workflow.
- [ ] Support per-app icons in the library and editor, with a default icon
  for apps that do not provide one.
