# SwiftMol

**A Modern, High-Performance Molecular Visualization & Inspection App for iOS in Swift.**

SwiftMol is the iOS sibling of [KotMol](https://github.com/naryzach/kotmol) and [OxideMol](https://github.com/naryzach/oxidemol), bringing hardware-accelerated 3D molecular visualization, PDB inspection, and wwPDB / RCSB fetching to your iPhone and iPad with Swift 5.9+, SwiftUI, and SceneKit (iOS 16 or later).

---

## Features

- **Scientific Dark HUD Theme**: Exact Tailwind Slate (`#0B0F19` / `#0F172A` / `#1E293B`) + Cyan/Violet palette matching Android KotMol, with monospace telemetry for PDB IDs, formulas, residue codes, and H-bond distances.
- **Full-Bleed 3D Viewport & Adaptive HUD**:
  - Floating top-left `⬢ SwiftMol [ID]` identity badge and top-right collapsible action menu (`⋮ / ✕`) with Annotate, Load Local PDB, Fetch PDB, Samples, Auto-Spin, Reset Camera, and Inspector.
  - Collapsible HUD with molecule metric pills, Representation chips, quick `Side chains` & `Waters` switches, Color Scheme chips, and an inline **More Display & Curation Settings** accordion. Collapsed, it is a summary capsule (`⬢ 1CRN • 331 atoms • Ball & Stick ^`). On a phone held sideways it sits at the left.
  - The structure is always fitted into the part of the screen that the bars and panels leave free.
  - One finger turns the structure, two fingers move and zoom it at the same time, a double tap goes back to the overview.
- **Residue-Level H-Bonds, Local Interaction Pocket & Focus Mode**:
  - Tap any atom to smoothly recenter and zoom onto the site, inspect it in the top-anchored Focus Card (with a one-tap `+ Pin` button, the coordinates of the file, and an `H-Bonds (N)` toggle), and reveal the **local interaction pocket** (focused residue + H-bond partner residues) in ball-and-stick even while in Ribbon, Backbone, or Wireframe mode.
  - Computes residue-level polar contacts across all polar atoms (`N`, `O`, `S`, `F`) within `2.1–3.6 Å`, including water-mediated contacts unless the waters are hidden, shown as dashed cyan lines with distance badges.
- **3D Labels & Custom Annotations**:
  - Automatic 3D labels (`Key Sites (S-S)`, `Every 5th Residue`, `All Residues`, `Ligands & Hetero`) that never cover each other, and pinned custom annotations by chain and residue number (also `-3` or `52A`).
  - Pins and notes are kept for each structure, by its ID or file name.
- **Flexible PDB Parsing & Direct RCSB Fetch**: local `.pdb`, `.ent` and `.gz` files, bundled samples, and live 4-character wwPDB / RCSB downloads (`1CRN`, `1UBQ`, `4HHB`, `7KRR`) that can be cancelled.
  - Of a file with many models the first one is shown, and of an atom with several possible places the most likely one.
  - Up to 250,000 atoms. mmCIF files are not supported, so very large structures cannot be fetched.
- **Representations & Color Schemes**: Ribbon (Cartoon) with helices, arrows and nucleic acids, Ball & Stick, Spacefill (vdW), Sticks, Backbone Trace, and Wireframe; CPK, Rainbow (N→C), Secondary Structure, Hydrophobicity, By Chain, B-Factor Heat, and Residue Type.

---

## How It Is Built

- `Sources/SwiftMolKit` has everything that needs no screen: the file reader, the download, contacts, colors, camera, labels, the triangles of the structure (one mesh, drawn by SceneKit), and `AppState`.
- `Sources/SwiftMolApp` has the screens. Triangles are made in the background, so that the app never waits for them.
- New source files have to be added to `SwiftMol.xcodeproj` as well, because the app compiles both folders into one target.

---

## Building & Testing

### Swift Package Manager (`SwiftMolKit`)
```bash
DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer swift test
```
Some of these tests let the graphics chip of the Mac draw a structure and look at the picture. None of them needs the internet.

### Tour of the screens (simulator)
`Tests/SwiftMolUITests` goes through the app like a person would. With `TEST_RUNNER_SCREENS` set to a folder, it saves a picture of every screen there.
```bash
TEST_RUNNER_SCREENS="$PWD/build/screens" xcrun xcodebuild test \
  -project SwiftMol.xcodeproj -scheme SwiftMol -destination "platform=iOS Simulator,name=iPhone 16"
```

### Xcode Release Build (iOS 16+)
```bash
DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer xcrun xcodebuild \
  -project SwiftMol.xcodeproj \
  -scheme SwiftMol \
  -configuration Release \
  -destination "generic/platform=iOS" \
  CODE_SIGN_IDENTITY="" CODE_SIGNING_REQUIRED=NO CODE_SIGNING_ALLOWED=NO \
  build
```
