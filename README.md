# ⬢ SwiftMol

**A Modern, High-Performance Molecular Visualization & Inspection App for iOS in Swift.**

SwiftMol is the iOS sibling of [KotMol](https://github.com/naryzach/kotmol) and [OxideMol](https://github.com/naryzach/oxidemol), bringing hardware-accelerated 3D molecular visualization, multi-format PDB inspection, and wwPDB / RCSB fetching to your iPhone and iPad with modern Swift 5.9+, SwiftUI, and SceneKit.

---

## ✨ Features

- **⚡ Blazingly Fast 3D Graphics**: Built natively on Apple SceneKit with Physically Based Shading / Blinn-Phong specular highlights and atmospheric depth cueing.
- **📂 Flexible PDB Parsing**: Fast pure-Swift PDB parser with $O(N)$ spatial grid covalent bond detection.
- **🌐 Direct RCSB Fetch**: Search and download any macromolecule directly from the wwPDB / RCSB archive by entering its 4-character identifier (e.g. `1CRN`, `1UBQ`, `4HHB`, `7KRR`).
- **🎨 Dynamic Color Palettes**:
  - **CPK / Element**: High-contrast atomic coloring.
  - **Rainbow**: N-terminus to C-terminus spectral gradient.
  - **Secondary Structure**: Distinct coloring for α-helices, β-sheets, and loops.
  - **Hydrophobicity**: Warm hydrophobic vs cool hydrophilic grouping.
  - **By Chain**: Okabe-Ito accessible categorical colors.
  - **B-Factor (Thermal)**: Continuous cool-to-warm temperature gradient.
  - **Residue Type**: Acidic, basic, polar, aliphatic, and aromatic groupings.
- **🧬 Comprehensive Representations**:
  - **Ball & Stick**: Van der Waals spheres with proportional covalent bonds.
  - **Spacefill (vdW)**: Space-filling van der Waals atomic radii.
  - **Sticks**: Licorice/stick representation.
  - **Ribbon (Cartoon)**: $C_\alpha$ cartoon ribbon trajectory.
  - **Backbone Trace**: $C_\alpha$ backbone ribbon trajectory.
  - **Wireframe**: High-speed skeletal bond mesh.
- **🔍 OxideMol-Style Interactive Atom Focus**:
  - Tap any atom to inspect coordinates, B-factor, occupancy, secondary structure, and live hydrogen bonds to nearby partner atoms with distance badges (in Å).
- **🛠️ Mobile Touch Controls**:
  - **1-Finger Drag**: 3D orbit rotation.
  - **2-Finger Drag**: Viewport pan.
  - **Pinch**: Smooth dolly zoom.
  - **Double Tap**: Recenter and reset camera.
  - **Quick Water Stripper**: One-tap toggle to hide/show solvent water molecules.
  - **Auto-Spin**: Smooth continuous model rotation.

---

## 🛠️ Building & Testing

### Swift Package Manager (Core Kit)
```bash
swift test
```

### Xcode Build
```bash
xcodebuild -project SwiftMol.xcodeproj -scheme SwiftMol -destination "generic/platform=iOS" -configuration Release build
```
