# KotMol & SwiftMol

**Modern, High-Performance Molecular Visualization & Inspection Apps for Android (Kotlin / OpenGL ES 2.0) and iOS (Swift / SwiftUI / SceneKit).**

KotMol (Android) and SwiftMol (`ios/`, iOS 16+) are the mobile siblings of [OxideMol](https://github.com/naryzach/oxidemol), bringing hardware-accelerated 3D molecular visualization, PDB inspection, residue-level hydrogen bond analysis, and wwPDB / RCSB fetching to mobile devices without heavyweight dependencies.

---

## Features (Android & iOS Parity)

- **Blazingly Fast 3D Graphics**: Native OpenGL ES 2.0 on Android and native SceneKit on iOS with specular lighting, depth fog, and smooth 60 FPS touch interaction.
- **Scientific Dark HUD**: Shared Tailwind Slate + Cyan/Violet HUD with a top-left identity badge, collapsible top-right vertical tool menu, top-anchored atom Focus Card (`+ Pin`, live `⚡ H-Bonds (N)` toggle), and a collapsible bottom HUD with inline display/curation settings.
- **Residue-Level H-Bonds & Local Interaction Pocket**: Tapping any atom smoothly focuses the camera, detects residue-level polar contacts (`N`, `O`, `S`, `F` within `2.1–3.6 Å`, including water-mediated contacts unless waters are stripped), highlights dashed cyan H-bonds with distance badges, and reveals the focused residue and partner residues in ball-and-stick even in Ribbon mode.
- **3D Labels & Custom Annotations**: Automatic labels (`Key Sites (S-S)`, `Every 5th Residue`, `All Residues`, `Ligands & Hetero`) plus pinned residue notes synced continuously during Auto-Spin.
- **Flexible PDB Parsing & Direct RCSB Fetch**: $O(N)$ spatial grid bond detection, local `.pdb` import, bundled samples, and live 4-character wwPDB / RCSB downloads (e.g. `1CRN`, `1UBQ`, `4HHB`, `7KRR`).
- **Dynamic Color Palettes**: CPK / Element, Rainbow (N→C), Secondary Structure, Hydrophobicity, By Chain, B-Factor (Thermal), and Residue Type.
- **Comprehensive Representations**: Ribbon (Cartoon), Ball & Stick, Spacefill (vdW), Sticks, Backbone Trace, and Wireframe.
- **Mobile Touch Controls**: 1-finger orbit, 2-finger pan, pinch zoom, double-tap reset, quick `Sidechains ON/OFF` & `Strip Waters` pills, and Auto-Spin.

### In the Android app

- **Files**: Reads `.pdb` and `.ent` files, also as `.gz`. Of NMR files the first model is shown, and of atoms with alternate places the most likely one. mmCIF files cannot be read yet.
- **Ribbon**: Follows the backbone, with arrows for strands. Ligands and ions are shown as ball & stick.
- **By Chain**: A color of its own for each of up to 12 chains.
- **Tap an atom**: Close-up of its residue with hydrogen bonds. Tap beside the structure or go back to leave it.
- **Labels, pins & notes**: Kept on the device for every structure, by its ID or file name.

---

## Platforms

- **Android (`app/`)**: Kotlin + Jetpack Compose + OpenGL ES 2.0. `./gradlew :app:testDebugUnitTest` also opens every screen without a phone and saves pictures of them in `app/build/screens`.
- **iOS (`ios/`)**: Swift 5.9+ + SwiftUI + SceneKit (`SwiftMolKit` + `SwiftMol` app). See [ios/README.md](ios/README.md) for SwiftPM tests and Xcode build commands.
