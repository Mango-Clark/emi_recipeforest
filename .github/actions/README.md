# Vendored artifact actions

These actions are based on `actions/upload-artifact` commit `cf430e030ddbb5b0abf93d22962f4752f3646cd9` and `actions/download-artifact` commit `9000827ccba6bdab643e8b6fd33ac0654aef8333`. Their MIT licenses are included in each directory. The package overrides select `undici` 6.29.1 and `fast-xml-parser` 5.12.1.

Use Node 24 and npm 11. Run `npm ci`, then `npm run release` in the respective directory to rebuild the bundles. The upload Action only vendors its upload entry point; the upstream release script also builds the unused merge entry point.

`setup-java` is based on `actions/setup-java` commit `60d2c8e17ef7d5b15559388ab6e3266c0092e942`, with its direct `fast-xml-parser` dependency pinned to 5.12.1. Its MIT license is included. Use Node 24 and npm 11, run `npm ci --ignore-scripts`, then `npm run build` to regenerate both entry points.
