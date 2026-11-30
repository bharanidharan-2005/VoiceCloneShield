#!/usr/bin/env python
"""Django's command-line utility for administrative tasks."""

import os
import sys
from pathlib import Path


def main() -> None:
    backend_dir = Path(__file__).resolve().parent
    project_root = backend_dir.parent
    for p in (str(project_root), str(backend_dir)):
        if p not in sys.path:
            sys.path.insert(0, p)

    os.environ["DJANGO_SETTINGS_MODULE"] = "voiceclone_backend.settings"
    from django.core.management import execute_from_command_line

    execute_from_command_line(sys.argv)


if __name__ == "__main__":
    main()
