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
            // Background fill
            appState.backgroundTheme.swiftUIColor
                .ignoresSafeArea()

            // 1. 3D SceneKit Viewport
            MolecularView(appState: appState)
                .ignoresSafeArea()

            // 2. 2D Overlay: OxideMol-style H-Bond Dashed Lines & Distance Badges
            if appState.focusedAtom != nil && !appState.focusedHBonds.isEmpty {
                Canvas { context, size in
                    for bond in appState.focusedHBonds {
                        var path = Path()
                        path.move(to: CGPoint(x: bond.screenX1, y: bond.screenY1))
                        path.addLine(to: CGPoint(x: bond.screenX2, y: bond.screenY2))

                        context.stroke(
                            path,
                            with: .color(Color.cyan),
                            style: StrokeStyle(lineWidth: 2.5, lineCap: .round, dash: [8, 5])
                        )

                        // Anchor circles
                        let r: CGFloat = 4.0
                        context.fill(Path(ellipseIn: CGRect(x: bond.screenX1 - r, y: bond.screenY1 - r, width: r * 2, height: r * 2)), with: .color(Color.cyan))
                        context.fill(Path(ellipseIn: CGRect(x: bond.screenX2 - r, y: bond.screenY2 - r, width: r * 2, height: r * 2)), with: .color(Color.cyan))
                    }
                }
                .allowsHitTesting(false)
                .ignoresSafeArea()

                // Floating distance pills at midpoint of H-bonds
                ForEach(appState.focusedHBonds) { bond in
                    Text(String(format: "%.2f Å", bond.distance))
                        .font(.system(size: 10, weight: .bold, design: .monospaced))
                        .foregroundColor(.black)
                        .padding(.horizontal, 6)
                        .padding(.vertical, 2)
                        .background(Color.cyan)
                        .clipShape(Capsule())
                        .shadow(color: .black.opacity(0.4), radius: 3)
                        .position(x: bond.midScreenX, y: bond.midScreenY)
                        .allowsHitTesting(false)
                }
            }

            // 3. 2D Overlay: 3D Residue Screen Labels & Custom Annotations
            if !appState.screenLabels.isEmpty {
                ForEach(appState.screenLabels) { item in
                    VStack(spacing: 1) {
                        Text(item.text)
                            .font(.system(size: 10, weight: .bold))
                            .foregroundColor(item.isKeySite ? .yellow : .white)

                        if let sub = item.subText {
                            Text(sub)
                                .font(.system(size: 8, weight: .semibold))
                                .foregroundColor(item.color)
                        }
                    }
                    .padding(.horizontal, 6)
                    .padding(.vertical, 2)
                    .background(Color.black.opacity(0.65))
                    .overlay(
                        RoundedRectangle(cornerRadius: 6)
                            .stroke(item.color.opacity(0.8), lineWidth: 1)
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 6))
                    .position(x: item.screenX, y: item.screenY - 18)
                    .allowsHitTesting(false)
                }
            }

            // 4. UI Layout: Top Navigation Bar & Bottom Controls
            VStack(spacing: 0) {
                // Top Bar
                topBar
                    .padding(.horizontal, 16)
                    .padding(.top, 8)

                Spacer()

                // Focus Card (when atom selected)
                if let atom = appState.focusedAtom {
                    AtomFocusCardView(
                        appState: appState,
                        atom: atom,
                        onAnnotateTapped: {
                            appState.showAnnotationSheet = true
                        }
                    )
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                    .padding(.bottom, 8)
                }

                // Bottom Floating Control Bar (Pills for Representation and Color Scheme)
                if appState.focusedAtom == nil {
                    bottomFloatingControls
                        .padding(.horizontal, 16)
                        .padding(.bottom, 12)
                }
            }

            // Loading overlay
            if appState.isLoading {
                ZStack {
                    Color.black.opacity(0.4)
                        .ignoresSafeArea()
                    VStack(spacing: 12) {
                        ProgressView()
                            .tint(.white)
                            .scaleEffect(1.3)
                        if let msg = appState.statusMessage {
                            Text(msg)
                                .font(.system(size: 13, weight: .medium))
                                .foregroundColor(.white)
                        }
                    }
                    .padding(20)
                    .background(Color.black.opacity(0.75))
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                }
            }
        }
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
                    }
                }
            case .failure(let err):
                appState.statusMessage = "File import error: \(err.localizedDescription)"
            }
        }
    }

    // MARK: - Top Navigation Bar

    private var topBar: some View {
        VStack(alignment: .leading, spacing: 10) {
            // Row 1: Identity & Structure Title
            HStack(spacing: 8) {
                Text(appState.molecule.id)
                    .font(.system(size: 13, weight: .heavy, design: .monospaced))
                    .foregroundColor(.black)
                    .padding(.horizontal, 7)
                    .padding(.vertical, 3)
                    .background(Color.cyan)
                    .clipShape(Capsule())

                Text(appState.molecule.title)
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(.white)
                    .lineLimit(1)

                Spacer()

                Text("\(appState.molecule.totalAtoms) atoms")
                    .font(.system(size: 12, weight: .semibold, design: .monospaced))
                    .foregroundColor(.gray)
            }

            // Row 2: Formula and Action Tools
            HStack(alignment: .center, spacing: 8) {
                Text(appState.molecule.formula.isEmpty ? "" : appState.molecule.formula)
                    .font(.system(size: 11, weight: .medium, design: .monospaced))
                    .foregroundColor(.gray)
                    .lineLimit(1)

                Spacer()

                // Quick Action Buttons
                HStack(spacing: 8) {
                    // Water Stripper Toggle
                    Button(action: {
                        appState.filterWaters.toggle()
                    }) {
                        Image(systemName: appState.filterWaters ? "drop.slash.fill" : "drop.fill")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(appState.filterWaters ? .orange : .white)
                            .frame(width: 32, height: 32)
                            .background(Color.white.opacity(0.12))
                            .clipShape(Circle())
                    }

                    // Auto Spin Toggle
                    Button(action: {
                        appState.autoSpin.toggle()
                    }) {
                        Image(systemName: "rotate.right")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(appState.autoSpin ? .cyan : .white)
                            .frame(width: 32, height: 32)
                            .background(appState.autoSpin ? Color.cyan.opacity(0.25) : Color.white.opacity(0.12))
                            .clipShape(Circle())
                    }

                    // Sample Molecules Picker Menu
                    Menu {
                        ForEach(Array(SampleMolecules.samples.enumerated()), id: \.element.id) { idx, sample in
                            Button(action: {
                                appState.loadSample(index: idx)
                            }) {
                                Text("\(sample.name)")
                            }
                        }
                    } label: {
                        Image(systemName: "flask.fill")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(.white)
                            .frame(width: 32, height: 32)
                            .background(Color.white.opacity(0.12))
                            .clipShape(Circle())
                    }

                    // RCSB Fetch Sheet Button
                    Button(action: {
                        appState.showFetchDialog = true
                    }) {
                        Image(systemName: "arrow.down.circle.fill")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundColor(.white)
                            .frame(width: 32, height: 32)
                            .background(Color.white.opacity(0.12))
                            .clipShape(Circle())
                    }

                    // Open Local PDB Button
                    Button(action: {
                        showFileImporter = true
                    }) {
                        Image(systemName: "folder.fill")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(.white)
                            .frame(width: 32, height: 32)
                            .background(Color.white.opacity(0.12))
                            .clipShape(Circle())
                    }

                    // Annotations Button
                    Button(action: {
                        appState.showAnnotationSheet = true
                    }) {
                        Image(systemName: "pencil.line")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(.white)
                            .frame(width: 32, height: 32)
                            .background(Color.white.opacity(0.12))
                            .clipShape(Circle())
                    }

                    // Settings & Inspector Button
                    Button(action: {
                        appState.showSettingsSheet = true
                    }) {
                        Image(systemName: "slider.horizontal.3")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(.white)
                            .frame(width: 32, height: 32)
                            .background(Color.white.opacity(0.12))
                            .clipShape(Circle())
                    }
                }
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background(
            RoundedRectangle(cornerRadius: 16)
                .fill(Color(red: 0.08, green: 0.11, blue: 0.16).opacity(0.85))
                .shadow(color: .black.opacity(0.4), radius: 8, x: 0, y: 3)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 16)
                .stroke(Color.white.opacity(0.12), lineWidth: 1)
        )
    }

    // MARK: - Bottom Floating Controls

    private var bottomFloatingControls: some View {
        VStack(spacing: 8) {
            // Header: Collapse/Expand indicator
            HStack {
                Text("CONTROLS")
                    .font(.system(size: 10, weight: .heavy))
                    .foregroundColor(.gray)

                Spacer()

                Button(action: {
                    withAnimation(.spring()) {
                        appState.isBottomMenuExpanded.toggle()
                    }
                }) {
                    Image(systemName: appState.isBottomMenuExpanded ? "chevron.down" : "chevron.up")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(.gray)
                }
            }
            .padding(.horizontal, 14)
            .padding(.top, 8)

            if appState.isBottomMenuExpanded {
                // Representations Horizontal Scroll
                VStack(alignment: .leading, spacing: 4) {
                    Text("REPRESENTATION")
                        .font(.system(size: 9, weight: .bold))
                        .foregroundColor(.gray)
                        .padding(.horizontal, 14)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(Representation.allCases, id: \.self) { rep in
                                Button(action: {
                                    appState.representation = rep
                                }) {
                                    Text(rep.displayName)
                                        .font(.system(size: 12, weight: appState.representation == rep ? .bold : .medium))
                                        .foregroundColor(appState.representation == rep ? .white : .gray)
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 6)
                                        .background(appState.representation == rep ? Color.blue : Color.white.opacity(0.08))
                                        .clipShape(Capsule())
                                }
                            }
                        }
                        .padding(.horizontal, 14)
                    }
                }

                // Color Schemes Horizontal Scroll
                VStack(alignment: .leading, spacing: 4) {
                    Text("COLOR SCHEME")
                        .font(.system(size: 9, weight: .bold))
                        .foregroundColor(.gray)
                        .padding(.horizontal, 14)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(ColorScheme.allCases, id: \.self) { scheme in
                                Button(action: {
                                    appState.colorScheme = scheme
                                }) {
                                    Text(scheme.displayName)
                                        .font(.system(size: 12, weight: appState.colorScheme == scheme ? .bold : .medium))
                                        .foregroundColor(appState.colorScheme == scheme ? .white : .gray)
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 6)
                                        .background(appState.colorScheme == scheme ? Color.cyan.opacity(0.8) : Color.white.opacity(0.08))
                                        .clipShape(Capsule())
                                }
                            }
                        }
                        .padding(.horizontal, 14)
                    }
                }
                .padding(.bottom, 8)
            }
        }
        .background(
            RoundedRectangle(cornerRadius: 16)
                .fill(Color(red: 0.08, green: 0.11, blue: 0.16).opacity(0.90))
                .shadow(color: .black.opacity(0.4), radius: 8, x: 0, y: 3)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 16)
                .stroke(Color.white.opacity(0.12), lineWidth: 1)
        )
    }
}
