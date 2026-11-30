"""WSGI config for voiceclone_backend project."""

import os
import sys
from pathlib import Path

from django.core.wsgi import get_wsgi_application

backend_dir = Path(__file__).resolve().parent.parent
project_root = backend_dir.parent
for p in (str(project_root), str(backend_dir)):
    if p not in sys.path:
        sys.path.insert(0, p)

os.environ["DJANGO_SETTINGS_MODULE"] = "voiceclone_backend.settings"

application = get_wsgi_application()
