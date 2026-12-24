#!/usr/bin/env python3
"""Regenerate the Aperture compiler seed from A Mini's compiler.mini.

Usage:
    python scripts/regenerate_seed.py --aperture-repo /path/to/aperture-runtime

This script:
  1. Compiles selfhost/compiler.mini using the installed A Mini Python package
  2. Verifies the output is valid bytecode v2
  3. Copies compiler.mini and compiler.amb to the Aperture assets directory

Requires the A Mini package to be installed (pip install -e /path/to/a-mini).
"""

from __future__ import annotations

import argparse
import shutil
import sys
from pathlib import Path


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--aperture-repo",
        type=Path,
        required=True,
        help="Path to the Aperture runtime checkout",
    )
    parser.add_argument(
        "--amini-repo",
        type=Path,
        default=Path(__file__).resolve().parents[1],
        help="Path to the A Mini checkout (defaults to parent of this script)",
    )
    args = parser.parse_args(argv)

    amini_repo = args.amini_repo.resolve()
    aperture_repo = args.aperture_repo.resolve()

    compiler_mini = amini_repo / "selfhost" / "compiler.mini"
    if not compiler_mini.is_file():
        print(f"error: {compiler_mini} not found", file=sys.stderr)
        return 1

    # Import A Mini from the checkout.
    sys.path.insert(0, str(amini_repo / "src"))
    try:
        from amini import compile_source
        from amini.bytecode import decode_bytecode
    except ImportError as error:
        print(f"error: cannot import A Mini from {amini_repo / 'src'}: {error}", file=sys.stderr)
        print("  Install it with: pip install -e /path/to/a-mini", file=sys.stderr)
        return 1

    source = compiler_mini.read_text(encoding="utf-8")
    bytecode = compile_source(source, optimize=True)

    # Verify the output is valid bytecode.
    decoded = decode_bytecode(bytecode)
    if decoded.get("version") != 2:
        print(f"error: unexpected bytecode version {decoded.get('version')}", file=sys.stderr)
        return 1

    assets_dir = aperture_repo / "app" / "src" / "main" / "assets" / "runtime"
    assets_dir.mkdir(parents=True, exist_ok=True)

    target_mini = assets_dir / "compiler.mini"
    target_amb = assets_dir / "compiler.amb"

    shutil.copy2(compiler_mini, target_mini)
    target_amb.write_text(bytecode, encoding="utf-8")

    print(f"Updated {target_mini}")
    print(f"Updated {target_amb}")
    print("Seed regenerated successfully.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
