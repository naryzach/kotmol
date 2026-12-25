# SwiftMol

**A Modern, High-Performance Molecular Visualization & Inspection App for iOS in Swift.**

SwiftMol is the iOS sibling of [KotMol](https://github.com/naryzach/kotmol) and [OxideMol](https://github.com/naryzach/oxidemol), bringing hardware-accelerated 3D molecular visualization, PDB inspection, and wwPDB / RCSB fetching to your iPhone and iPad with Swift 5.9+, SwiftUI, and SceneKit (iOS 16 or later).

---

## Features

- **Scientific Dark HUD Theme**: Exact Tailwind Slate (`#0B0F19` / `#0F172A` / `#1E293B`) + Cyan/Violet palette matching Android KotMol, with monospace telemetry for PDB IDs, formulas, residue codes, and H-bond distances.
- **Full-Bleed 3D Viewport & Adaptive HUD**:
  - Floating top-left `⬢ SwiftMol [ID]` identity badge and top-right collapsible vertical action menu (`⋮ / ✕`) with Annotate, Load Local PDB, Fetch PDB, Samples, Auto-Spin, Reset Camera, and Inspector.
  - Collapsible bottom HUD with molecule metric pills, Representation chips, quick `Sidechains ON/OFF` & `Strip Waters` pills, Color Scheme chips, and an inline **More Display & Curation Settings** accordion — collapsing cleanly into a centered summary capsule (`⬢ 1CRN • 331 atoms • Ball & Stick ^`).
- **Residue-Level H-Bonds, Local Interaction Pocket & Focus Mode**:
  - Tap any atom to smoothly recenter and zoom the camera onto the site, inspect residue/atom metadata in the top-anchored Focus Card (with a one-tap `+ Pin` button and live `⚡ H-Bonds (N)` toggle), and reveal the **local interaction pocket** (focused residue + H-bond partner residues) in ball-and-stick even while in Ribbon, Backbone, or Wireframe mode.
  - Computes residue-level polar contacts across all polar atoms (`N`, `O`, `S`, `F`) within `2.1–3.6 Å`, including water-mediated contacts unless `Strip Waters` is active, rendered with dashed cyan 3D cylinders and distance badges.
- **3D Labels & Custom Annotations**:
  - Automatic 3D labels (`Key Sites (S-S)`, `Every 5th Residue`, `All Residues`, `Ligands & Hetero`) and pinned custom 3D residue annotations with live `RES #` preview and one-tap **Clear All**, continuously frame-synced during Auto-Spin and camera transitions.
- **Flexible PDB Parsing & Direct RCSB Fetch**: Pure-Swift PDB parser with $O(N)$ spatial grid covalent bond detection, local `.pdb` import, bundled samples, and live 4-character wwPDB / RCSB downloads (`1CRN`, `1UBQ`, `4HHB`, `7KRR`).
- **Representations & Color Schemes**: Ribbon (Cartoon), Ball & Stick, Spacefill (vdW), Sticks, Backbone Trace, and Wireframe; CPK, Rainbow (N→C), Secondary Structure, Hydrophobicity, By Chain, B-Factor Heat, and Residue Type.

---

## Building & Testing

### Swift Package Manager (`SwiftMolKit`)
```bash
DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer swift test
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
