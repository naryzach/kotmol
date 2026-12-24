# KotMol

**A Modern, High-Performance Molecular Visualization & Inspection App for Android in Kotlin.**

KotMol is the mobile sibling of [OxideMol](https://github.com/naryzach/oxidemol), bringing hardware-accelerated 3D molecular visualization, PDB inspection, and wwPDB / RCSB fetching to your Android phone without heavyweight dependencies.

---

## Features

- **Blazingly Fast 3D Graphics**: Built on native OpenGL ES 2.0 with custom point-sprite sphere shaders and Blinn-Phong specular lighting.
- **Flexible PDB Parsing**: Fast pure-Kotlin PDB parser with $O(N)$ spatial grid covalent bond detection. Reads `.pdb` and `.ent` files, also as `.gz`. Of NMR files the first model is shown, and of atoms with alternate places the most likely one. mmCIF files cannot be read yet.
- **Direct RCSB Fetch**: Download any macromolecule directly from the wwPDB / RCSB archive by entering its 4-character identifier (e.g. `1CRN`, `1UBQ`, `4HHB`, `7KRR`).
- **Dynamic Color Palettes**:
  - **CPK / Element**: High-contrast atomic coloring.
  - **Rainbow**: N-terminus to C-terminus gradient.
  - **Secondary Structure**: Distinct coloring for helices, sheets, and loops.
  - **Hydrophobicity**: Hydrophobic vs hydrophilic grouping.
  - **By Chain**: A color of its own for each of up to 12 chains.
  - **B-Factor (Thermal)**: Continuous cool-to-warm temperature gradient.
  - **Residue Type**: Polar, acidic, basic, and hydrophobic groupings.
- **Comprehensive Representations**:
  - **Ribbon (Cartoon)**: Smooth 3D ribbon that follows the backbone, with arrows for strands. Ligands and ions are shown as ball & stick.
  - **Ball & Stick**: Van der Waals spheres with proportional covalent bonds.
  - **Spacefill (vdW)**: Space-filling van der Waals atomic radii.
  - **Sticks**: Licorice/stick representation.
  - **Backbone Trace**: $C_\alpha$ backbone ribbon trajectory.
  - **Wireframe**: Skeletal bond lines.
- **Mobile Touch Controls**:
  - **1-Finger Drag**: 3D orbit rotation.
  - **2-Finger Drag**: Viewport pan.
  - **2-Finger Pinch**: Smooth zoom around the fingers.
  - **Tap an Atom**: Close-up of its residue with hydrogen bonds. Tap beside the structure or go back to leave it.
  - **Double Tap**: Recenter and reset camera.
  - **Water Stripper**: One-tap toggle to hide/show solvent water molecules.
- **Labels, Pins & Notes**: Kept on the device for every structure, by its ID or file name.

## Tests

`./gradlew :app:testDebugUnitTest` also opens every screen without a phone and saves pictures of them in `app/build/screens`.
