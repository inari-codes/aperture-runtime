# Aperture roadmap

## Runtime and Android

- [x] Automate compiler seed regeneration during development when
  `compiler.mini` changes. Verify the generated `compiler.amb` before use.
  See `scripts/regenerate_seed.py`.
- [ ] Design an Android-specific component API for A Mini applications.
  Document component lifecycle and how it relates to the existing GUI calls.
- [ ] Evaluate migrating the host UI and native component adapter to Jetpack
  Compose. Preserve existing A Mini GUI behavior during the migration.
- [ ] Measure app startup and compilation time on devices. Explore caching
  compiled bytecode and invalidating it when source or compiler versions change.

## App library

- [x] Add app export for source files and modules. Portable JSON bundle
  format (`aperture-app-bundle`) with import/export support in AppStore
  and an Export button in the library.
- [x] Support per-app icons in the library and editor, with a default icon
  (colored circle with app initial) for apps that do not provide one.
