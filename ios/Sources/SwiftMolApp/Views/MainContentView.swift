import SwiftUI
import UniformTypeIdentifiers
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

public struct MainContentView: View {
    @StateObject private var appState = AppState()
    @State private var showFileImporter = false

    public init() {}

    public var body: some View {
        ZStack(alignment: .top) {
            // 0. Canvas Background Fill
            appState.backgroundTheme.swiftUIColor
                .ignoresSafeArea()

            // 1. Full-Bleed 3D SceneKit Viewport
            MolecularView(appState: appState)
                .ignoresSafeArea()

            // 2a. 2D Overlay: OxideMol-Style H-Bond Dashed Lines & Distance Badges
            if appState.showFocusedHBonds && appState.focusedAtom != nil && !appState.focusedHBonds.isEmpty {
                Canvas { context, _ in
                    for bond in appState.focusedHBonds {
                        var path = Path()
                        path.move(to: CGPoint(x: bond.screenX1, y: bond.screenY1))
                        path.addLine(to: CGPoint(x: bond.screenX2, y: bond.screenY2))

                        context.stroke(
                            path,
                            with: .color(SwiftMolTheme.cyan400),
                            style: StrokeStyle(lineWidth: 2.2, lineCap: .round, dash: [7, 5])
                        )

                        let r: CGFloat = 3.5
                        context.fill(
                            Path(ellipseIn: CGRect(x: bond.screenX1 - r, y: bond.screenY1 - r, width: r * 2, height: r * 2)),
                            with: .color(SwiftMolTheme.cyan400)
                        )
                        context.fill(
                            Path(ellipseIn: CGRect(x: bond.screenX2 - r, y: bond.screenY2 - r, width: r * 2, height: r * 2)),
                            with: .color(SwiftMolTheme.cyan400)
                        )
                    }
                }
                .allowsHitTesting(false)
                .ignoresSafeArea()

                ForEach(appState.focusedHBonds) { bond in
                    HStack(spacing: 4) {
                        Circle()
                            .fill(SwiftMolTheme.cyan400)
                            .frame(width: 5, height: 5)
                        Text(String(format: "H-Bond %.2f Å", bond.distance))
                            .font(SwiftMolTheme.monoFont(size: 9, weight: .semibold))
                            .foregroundColor(.white)
                    }
                    .padding(.horizontal, 6)
                    .padding(.vertical, 2.5)
                    .background(SwiftMolTheme.slate950.opacity(0.90))
                    .overlay(
                        RoundedRectangle(cornerRadius: 6)
                            .stroke(SwiftMolTheme.cyan400.opacity(0.85), lineWidth: 1)
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 6))
                    .shadow(color: .black.opacity(0.4), radius: 3)
                    .position(x: bond.midScreenX, y: bond.midScreenY)
                    .allowsHitTesting(false)
                    .ignoresSafeArea()
                }
            }

            // 2b. 2D Overlay: Projected 3D Labels & Custom Pinned Annotations
            if !appState.screenLabels.isEmpty {
                ForEach(appState.screenLabels) { item in
                    Group {
                        if item.isCustom {
                            HStack(spacing: 4) {
                                Text("📍")
                                    .font(.system(size: 10))
                                VStack(alignment: .leading, spacing: 1) {
                                    Text(item.text)
                                        .font(.system(size: 10.5, weight: .bold))
                                        .foregroundColor(.white)
                                    if let sub = item.subText {
                                        Text(sub)
                                            .font(SwiftMolTheme.monoFont(size: 8.5, weight: .semibold))
                                            .foregroundColor(item.color)
                                    }
                                }
                            }
                            .padding(.horizontal, 7)
                            .padding(.vertical, 4)
                            .background(SwiftMolTheme.slate950.opacity(0.92))
                            .overlay(
                                RoundedRectangle(cornerRadius: 8)
                                    .stroke(item.color, lineWidth: 1.5)
                            )
                            .clipShape(RoundedRectangle(cornerRadius: 8))
                        } else {
                            Text(item.text)
                                .font(SwiftMolTheme.monoFont(size: 10, weight: .bold))
                                .foregroundColor(item.isKeySite ? SwiftMolTheme.disulfideGold : .white)
                                .padding(.horizontal, 5)
                                .padding(.vertical, 2)
                                .background(SwiftMolTheme.slate950.opacity(0.85))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 6)
                                        .stroke(
                                            item.isKeySite ? SwiftMolTheme.disulfideBorder : SwiftMolTheme.cyan400.opacity(0.65),
                                            lineWidth: 1
                                        )
                                )
                                .clipShape(RoundedRectangle(cornerRadius: 6))
                        }
                    }
                    .position(x: item.screenX, y: item.screenY - 14)
                    .allowsHitTesting(false)
                    .ignoresSafeArea()
                }
            }

            // 3. Floating Top Bar: Top-Left Badge & Top-Right Collapsible Vertical Action Menu
            HStack(alignment: .top) {
                topLeftBadge
                Spacer()
                topRightActionMenu
            }
            .padding(.horizontal, 14)
            .padding(.top, 8)
            .zIndex(20)

            // 4. Top-Anchored Focus Card (leaves room for top-right menu button & avoids bottom HUD overlap)
            if let atom = appState.focusedAtom {
                AtomFocusCardView(
                    appState: appState,
                    atom: atom,
                    onQuickPinTapped: {
                        appState.addAnnotation(
                            resSeq: atom.resSeq,
                            resName: atom.resName,
                            text: "\(atom.resName) \(atom.resSeq) site",
                            colorHex: 0x38BDF8
                        )
                        appState.statusMessage = "Pinned \(atom.resName) \(atom.resSeq)"
                    },
                    onCloseTapped: {
                        withAnimation(.easeInOut(duration: 0.2)) {
                            appState.clearAtomFocus()
                        }
                    }
                )
                .padding(.top, 54)
                .padding(.leading, 14)
                .padding(.trailing, 58)
                .transition(.move(edge: .top).combined(with: .opacity))
                .zIndex(15)
            } else if let status = appState.statusMessage, !appState.isLoading {
                // Status Toast Banner
                statusToastBanner(status)
                    .padding(.top, 54)
                    .padding(.horizontal, 16)
                    .transition(.opacity.combined(with: .move(edge: .top)))
                    .zIndex(14)
            }

            // 5. Collapsible Bottom Scientific HUD / Floating Summary Capsule
            VStack {
                Spacer()
                bottomHudContainer
                    .padding(.horizontal, 12)
                    .padding(.bottom, 8)
            }
            .zIndex(10)

            // 6. Loading Overlay
            if appState.isLoading {
                ZStack {
                    Color.black.opacity(0.55)
                        .ignoresSafeArea()
                    VStack(spacing: 14) {
                        ProgressView()
                            .tint(SwiftMolTheme.cyan400)
                            .scaleEffect(1.25)
                        Text(appState.statusMessage ?? "Processing...")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundColor(.white)
                    }
                    .padding(24)
                    .background(SwiftMolTheme.slate900)
                    .overlay(
                        RoundedRectangle(cornerRadius: 16)
                            .stroke(SwiftMolTheme.cyan400, lineWidth: 1)
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                }
                .zIndex(30)
            }
        }
        .animation(.easeInOut(duration: 0.2), value: appState.focusedAtom?.serial)
        .animation(.easeInOut(duration: 0.2), value: appState.isTopBarActionsExpanded)
        .sheet(isPresented: $appState.showFetchDialog) {
            FetchPdbSheet(appState: appState)
        }
        .sheet(isPresented: $appState.showAnnotationSheet) {
            AnnotationsAndNotesSheet(appState: appState)
        }
        .sheet(isPresented: $appState.showSettingsSheet) {
            SettingsAndInspectorSheet(appState: appState)
        }
        .fileImporter(
            isPresented: $showFileImporter,
            allowedContentTypes: [UTType(filenameExtension: "pdb") ?? .data, .plainText],
            allowsMultipleSelection: false
        ) { result in
            switch result {
            case .success(let urls):
                guard let selectedUrl = urls.first else { return }
                if selectedUrl.startAccessingSecurityScopedResource() {
                    defer { selectedUrl.stopAccessingSecurityScopedResource() }
                    if let text = try? String(contentsOf: selectedUrl) {
                        let title = selectedUrl.deletingPathExtension().lastPathComponent
                        appState.loadPdbContent(text, title: title)
                    } else {
                        appState.statusMessage = "Failed to read selected file"
                    }
                }
            case .failure(let err):
                appState.statusMessage = "File import error: \(err.localizedDescription)"
            }
        }
    }

    // MARK: - Top-Left Floating Identity Badge (`⬢ SwiftMol [ID]`)

    private var topLeftBadge: some View {
        HStack(spacing: 6) {
            Text("⬢")
                .font(.system(size: 16, weight: .bold))
                .foregroundColor(SwiftMolTheme.cyan400)

            Text("SwiftMol")
                .font(.system(size: 14, weight: .bold))
                .foregroundColor(.white)

            Text(appState.molecule.id)
                .font(SwiftMolTheme.monoFont(size: 11, weight: .semibold))
                .foregroundColor(SwiftMolTheme.cyan400)
                .padding(.horizontal, 6)
                .padding(.vertical, 2)
                .background(SwiftMolTheme.cyan500.opacity(0.2))
                .clipShape(RoundedRectangle(cornerRadius: 6))
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 6)
        .background(SwiftMolTheme.slate900.opacity(0.88))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(SwiftMolTheme.slate700, lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }

    // MARK: - Top-Right Collapsible Vertical Action Menu (`⋮ / ✕`)

    private var hasActiveAnnotationsOrLabels: Bool {
        !appState.customAnnotations.isEmpty || appState.labelMode != .none
    }

    private var topRightActionMenu: some View {
        VStack(spacing: 2) {
            // Toggle Button (⋮ / ✕)
            Button(action: {
                withAnimation(.easeInOut(duration: 0.2)) {
                    appState.isTopBarActionsExpanded.toggle()
                }
            }) {
                Image(systemName: appState.isTopBarActionsExpanded ? "xmark" : "ellipsis")
                    .rotationEffect(appState.isTopBarActionsExpanded ? .zero : .degrees(90))
                    .font(.system(size: 15, weight: .bold))
                    .foregroundColor(SwiftMolTheme.cyan400)
                    .frame(width: 34, height: 34)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Quick Actions & Tools")

            if appState.isTopBarActionsExpanded {
                VStack(spacing: 2) {
                    // 1. Annotations & 3D Pins
                    actionMenuIconButton(
                        systemName: "pencil",
                        tint: hasActiveAnnotationsOrLabels ? SwiftMolTheme.cyan400 : .white,
                        label: "Annotations & 3D Labels"
                    ) {
                        appState.isTopBarActionsExpanded = false
                        appState.showAnnotationSheet = true
                    }

                    // 2. Load Local PDB
                    actionMenuIconButton(
                        systemName: "folder",
                        tint: SwiftMolTheme.cyan400,
                        label: "Load Local PDB"
                    ) {
                        appState.isTopBarActionsExpanded = false
                        showFileImporter = true
                    }

                    // 3. Fetch PDB (RCSB wwPDB)
                    actionMenuIconButton(
                        systemName: "icloud.and.arrow.down",
                        tint: .white,
                        label: "Fetch PDB"
                    ) {
                        appState.isTopBarActionsExpanded = false
                        appState.showFetchDialog = true
                    }

                    // 4. Sample Molecules Menu
                    Menu {
                        ForEach(Array(SampleMolecules.samples.enumerated()), id: \.element.id) { idx, sample in
                            Button(action: {
                                appState.isTopBarActionsExpanded = false
                                appState.loadSample(index: idx)
                            }) {
                                if idx == appState.currentSampleIndex {
                                    Label(sample.name, systemImage: "checkmark")
                                } else {
                                    Text(sample.name)
                                }
                            }
                        }
                    } label: {
                        Image(systemName: "list.bullet")
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundColor(.white)
                            .frame(width: 34, height: 34)
                    }
                    .accessibilityLabel("Sample Molecules")

                    // 5. Auto-Spin Turntable
                    actionMenuIconButton(
                        systemName: "arrow.triangle.2.circlepath",
                        tint: appState.autoSpin ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate400,
                        label: "Auto-Spin"
                    ) {
                        appState.autoSpin.toggle()
                    }

                    // 6. Reset Camera / Overview
                    actionMenuIconButton(
                        systemName: "arrow.counterclockwise",
                        tint: SwiftMolTheme.slate400,
                        label: "Reset Camera"
                    ) {
                        appState.requestCameraReset()
                    }

                    // 7. Structure Inspector & Full Settings
                    actionMenuIconButton(
                        systemName: "slider.horizontal.3",
                        tint: SwiftMolTheme.slate300,
                        label: "Inspector"
                    ) {
                        appState.isTopBarActionsExpanded = false
                        appState.showSettingsSheet = true
                    }
                }
                .padding(.top, 2)
                .transition(.opacity.combined(with: .scale(scale: 0.9, anchor: .top)))
            }
        }
        .padding(2)
        .background(SwiftMolTheme.slate900.opacity(0.92))
        .overlay(
            RoundedRectangle(cornerRadius: 14)
                .stroke(
                    hasActiveAnnotationsOrLabels ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate700,
                    lineWidth: 1
                )
        )
        .clipShape(RoundedRectangle(cornerRadius: 14))
    }

    private func actionMenuIconButton(
        systemName: String,
        tint: Color,
        label: String,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Image(systemName: systemName)
                .font(.system(size: 15, weight: .semibold))
                .foregroundColor(tint)
                .frame(width: 34, height: 34)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }

    // MARK: - Status Toast Banner

    private func statusToastBanner(_ message: String) -> some View {
        HStack(spacing: 8) {
            Text(message)
                .font(.system(size: 12, weight: .medium))
                .foregroundColor(.white)
                .lineLimit(2)

            Button("OK") {
                withAnimation {
                    appState.dismissStatus()
                }
            }
            .font(.system(size: 11, weight: .bold))
            .foregroundColor(SwiftMolTheme.cyan400)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 8)
        .background(SwiftMolTheme.slate800)
        .overlay(
            RoundedRectangle(cornerRadius: 10)
                .stroke(SwiftMolTheme.cyan400.opacity(0.6), lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: 10))
    }

    // MARK: - Collapsible Bottom HUD & Summary Capsule

    private var bottomHudContainer: some View {
        Group {
            if appState.isBottomMenuExpanded {
                expandedBottomHud
                    .transition(.move(edge: .bottom).combined(with: .opacity))
            } else {
                collapsedSummaryCapsule
                    .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
    }

    private var expandedBottomHud: some View {
        ScrollView(.vertical, showsIndicators: false) {
            VStack(alignment: .leading, spacing: 10) {
                // Title row (Tap to collapse)
                Button(action: {
                    withAnimation(.spring(response: 0.32, dampingFraction: 0.85)) {
                        appState.isBottomMenuExpanded = false
                    }
                }) {
                    HStack {
                        Text(appState.molecule.title)
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(.white)
                            .lineLimit(1)
                            .truncationMode(.tail)

                        Spacer()

                        Image(systemName: "chevron.down")
                            .font(.system(size: 14, weight: .bold))
                            .foregroundColor(SwiftMolTheme.cyan400)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)

                // Molecule Summary Metric Pills
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        metricPill(label: "Atoms", value: "\(appState.molecule.totalAtoms)")
                        metricPill(label: "Bonds", value: "\(appState.molecule.totalBonds)")
                        metricPill(label: "Chains", value: "\(appState.molecule.totalChains)")
                        if !appState.molecule.formula.isEmpty {
                            metricPill(label: "Formula", value: appState.molecule.formula)
                        }
                        if appState.molecule.molecularWeight > 0 {
                            metricPill(label: "MW", value: "\(Int(appState.molecule.molecularWeight)) Da")
                        }
                    }
                }

                // Representation Chips (Cyan accent, Ribbon first)
                VStack(alignment: .leading, spacing: 5) {
                    SwiftMolTheme.sectionHeader("REPRESENTATION")

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            ForEach(Representation.allCases, id: \.self) { rep in
                                let isSelected = appState.representation == rep
                                Button(action: {
                                    appState.representation = rep
                                }) {
                                    Text(rep.displayName)
                                        .font(.system(size: 11, weight: isSelected ? .bold : .medium))
                                        .foregroundColor(isSelected ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate400)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 6)
                                        .background(isSelected ? SwiftMolTheme.cyan500.opacity(0.25) : SwiftMolTheme.slate800)
                                        .overlay(
                                            RoundedRectangle(cornerRadius: 8)
                                                .stroke(isSelected ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate700, lineWidth: 1)
                                        )
                                        .clipShape(RoundedRectangle(cornerRadius: 8))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }

                // Color & Structure Header + Quick Sidechains & Waters Pills
                VStack(alignment: .leading, spacing: 5) {
                    HStack {
                        SwiftMolTheme.sectionHeader("COLOR & STRUCTURE")

                        Spacer()

                        HStack(spacing: 6) {
                            // Sidechains ON/OFF quick pill
                            Button(action: {
                                appState.filterSideChains.toggle()
                            }) {
                                let sidechainsOn = !appState.filterSideChains
                                Text(sidechainsOn ? "Sidechains ON" : "Sidechains OFF")
                                    .font(.system(size: 10, weight: .semibold))
                                    .foregroundColor(sidechainsOn ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate400)
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 4)
                                    .background(sidechainsOn ? SwiftMolTheme.cyan500.opacity(0.20) : SwiftMolTheme.slate800)
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 8)
                                            .stroke(sidechainsOn ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate700, lineWidth: 1)
                                    )
                                    .clipShape(RoundedRectangle(cornerRadius: 8))
                            }
                            .buttonStyle(.plain)

                            // Strip Waters quick pill
                            Button(action: {
                                appState.filterWaters.toggle()
                            }) {
                                HStack(spacing: 3) {
                                    Image(systemName: appState.filterWaters ? "drop.slash.fill" : "drop.fill")
                                        .font(.system(size: 10))
                                    Text(appState.filterWaters ? "Waters Hidden" : "Strip Waters")
                                        .font(.system(size: 10, weight: .semibold))
                                }
                                .foregroundColor(appState.filterWaters ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate400)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(appState.filterWaters ? SwiftMolTheme.cyan500.opacity(0.20) : SwiftMolTheme.slate800)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 8)
                                        .stroke(appState.filterWaters ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate700, lineWidth: 1)
                                )
                                .clipShape(RoundedRectangle(cornerRadius: 8))
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    // Color Scheme Chips (Violet accent)
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            ForEach(ColorScheme.allCases, id: \.self) { scheme in
                                let isSelected = appState.colorScheme == scheme
                                Button(action: {
                                    appState.colorScheme = scheme
                                }) {
                                    Text(scheme.displayName)
                                        .font(.system(size: 11, weight: isSelected ? .bold : .medium))
                                        .foregroundColor(isSelected ? SwiftMolTheme.violet300 : SwiftMolTheme.slate400)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 6)
                                        .background(isSelected ? SwiftMolTheme.violet500.opacity(0.25) : SwiftMolTheme.slate800)
                                        .overlay(
                                            RoundedRectangle(cornerRadius: 8)
                                                .stroke(isSelected ? SwiftMolTheme.violet300 : SwiftMolTheme.slate700, lineWidth: 1)
                                        )
                                        .clipShape(RoundedRectangle(cornerRadius: 8))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }

                // Inline "More Display & Curation Settings" Accordion
                VStack(alignment: .leading, spacing: 0) {
                    Button(action: {
                        withAnimation(.easeInOut(duration: 0.2)) {
                            appState.isExtraSettingsExpanded.toggle()
                        }
                    }) {
                        HStack {
                            Image(systemName: "slider.horizontal.3")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundColor(SwiftMolTheme.cyan400)
                            Text("More Display & Curation Settings")
                                .font(.system(size: 12, weight: .medium))
                                .foregroundColor(.white)
                            Spacer()
                            Image(systemName: appState.isExtraSettingsExpanded ? "chevron.up" : "chevron.down")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundColor(SwiftMolTheme.cyan400)
                        }
                        .padding(.vertical, 4)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)

                    if appState.isExtraSettingsExpanded {
                        VStack(alignment: .leading, spacing: 6) {
                            Divider().background(SwiftMolTheme.slate700).padding(.vertical, 4)

                            hudSwitchRow(
                                title: "Highlight Disulfide Bridges (S-S)",
                                subtitle: "Render covalent disulfide bonds with bright gold highlights",
                                isOn: $appState.highlightDisulfides
                            )
                            hudSwitchRow(
                                title: "Global Polar Contacts (H-Bonds)",
                                subtitle: "Display backbone and polar sidechain hydrogen bonds",
                                isOn: $appState.showPolarContacts
                            )
                            hudSwitchRow(
                                title: "Strip Hydrogens",
                                subtitle: "Hide hydrogen atoms for cleaner structural overview",
                                isOn: $appState.filterHydrogens
                            )
                            hudSwitchRow(
                                title: "Strip Ligands / Heteroatoms",
                                subtitle: "Hide non-polymer ligands, ions, and cofactors",
                                isOn: $appState.filterLigands
                            )
                            hudSwitchRow(
                                title: "Depth Cueing (Distance Fog)",
                                subtitle: "Atmospheric attenuation to enhance 3D depth perception",
                                isOn: $appState.depthCueing
                            )

                            SwiftMolTheme.sectionHeader("BACKGROUND CANVAS THEME")
                                .padding(.top, 6)

                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 6) {
                                    ForEach(BackgroundTheme.allCases, id: \.self) { theme in
                                        let isSelected = appState.backgroundTheme == theme
                                        Button(action: {
                                            appState.backgroundTheme = theme
                                        }) {
                                            Text(theme.displayName)
                                                .font(.system(size: 11, weight: isSelected ? .bold : .medium))
                                                .foregroundColor(isSelected ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate400)
                                                .padding(.horizontal, 10)
                                                .padding(.vertical, 5)
                                                .background(isSelected ? SwiftMolTheme.cyan500.opacity(0.25) : SwiftMolTheme.slate900)
                                                .overlay(
                                                    RoundedRectangle(cornerRadius: 8)
                                                        .stroke(isSelected ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate700, lineWidth: 1)
                                                )
                                                .clipShape(RoundedRectangle(cornerRadius: 8))
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                            }
                        }
                        .padding(.top, 4)
                    }
                }
                .padding(10)
                .background(SwiftMolTheme.slate800)
                .overlay(
                    RoundedRectangle(cornerRadius: 10)
                        .stroke(SwiftMolTheme.slate700, lineWidth: 1)
                )
                .clipShape(RoundedRectangle(cornerRadius: 10))
            }
            .padding(14)
        }
        .frame(maxHeight: appState.isExtraSettingsExpanded ? 430 : 275)
        .fixedSize(horizontal: false, vertical: true)
        .background(SwiftMolTheme.slate900.opacity(0.94))
        .overlay(
            RoundedRectangle(cornerRadius: 18)
                .stroke(SwiftMolTheme.slate700, lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: 18))
        .shadow(color: .black.opacity(0.45), radius: 12, x: 0, y: 4)
    }

    private var collapsedSummaryCapsule: some View {
        Button(action: {
            withAnimation(.spring(response: 0.32, dampingFraction: 0.85)) {
                appState.isBottomMenuExpanded = true
            }
        }) {
            HStack(spacing: 6) {
                Text("⬢ \(appState.molecule.id)")
                    .font(SwiftMolTheme.monoFont(size: 12, weight: .bold))
                    .foregroundColor(SwiftMolTheme.cyan400)

                Text("•")
                    .font(.system(size: 11))
                    .foregroundColor(SwiftMolTheme.slate700)

                Text("\(appState.molecule.totalAtoms) atoms")
                    .font(.system(size: 11, weight: .medium))
                    .foregroundColor(.white)

                Text("•")
                    .font(.system(size: 11))
                    .foregroundColor(SwiftMolTheme.slate700)

                Text(appState.representation.displayName)
                    .font(.system(size: 11, weight: .medium))
                    .foregroundColor(SwiftMolTheme.slate400)
                    .lineLimit(1)

                Image(systemName: "chevron.up")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(SwiftMolTheme.cyan400)
                    .padding(.leading, 2)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 9)
            .background(SwiftMolTheme.slate900.opacity(0.90))
            .overlay(
                Capsule()
                    .stroke(SwiftMolTheme.cyan400.opacity(0.6), lineWidth: 1)
            )
            .clipShape(Capsule())
            .shadow(color: .black.opacity(0.4), radius: 8, x: 0, y: 3)
        }
        .buttonStyle(.plain)
    }

    // MARK: - Subcomponents

    private func metricPill(label: String, value: String) -> some View {
        HStack(spacing: 3) {
            Text("\(label):")
                .font(.system(size: 11, weight: .medium))
                .foregroundColor(SwiftMolTheme.slate400)
            Text(value)
                .font(SwiftMolTheme.monoFont(size: 11, weight: .bold))
                .foregroundColor(SwiftMolTheme.cyan400)
                .lineLimit(1)
        }
        .padding(.horizontal, 8)
        .padding(.vertical, 4)
        .background(SwiftMolTheme.slate800)
        .overlay(
            RoundedRectangle(cornerRadius: 8)
                .stroke(SwiftMolTheme.slate700, lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: 8))
    }

    private func hudSwitchRow(title: String, subtitle: String, isOn: Binding<Bool>) -> some View {
        HStack(spacing: 10) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(.white)
                Text(subtitle)
                    .font(.system(size: 10))
                    .foregroundColor(SwiftMolTheme.slate400)
            }
            Spacer()
            Toggle("", isOn: isOn)
                .labelsHidden()
                .tint(SwiftMolTheme.cyan500)
        }
        .padding(.vertical, 2)
    }
}
