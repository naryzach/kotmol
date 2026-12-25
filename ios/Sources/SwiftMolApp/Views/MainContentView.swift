import SwiftUI
import UniformTypeIdentifiers
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

/// What lies over the structure.
private enum Part { case badge, menu, card, panel }

private struct Covered: PreferenceKey {
    static let defaultValue: [Part: CGRect] = [:]

    static func reduce(value: inout [Part: CGRect], nextValue: () -> [Part: CGRect]) { value.merge(nextValue()) { $1 } }
}

private extension View {
    /// Tells where on the screen this is, so that the structure can be shown beside it.
    func covers(_ part: Part) -> some View {
        background(GeometryReader { Color.clear.preference(key: Covered.self, value: [part: $0.frame(in: .global)]) })
    }
}

public struct MainContentView: View {
    @StateObject private var appState = AppState()
    @StateObject private var port = ViewPort()
    @Environment(\.verticalSizeClass) private var verticalSizeClass
    @State private var covered: [Part: CGRect] = [:]
    @State private var showFileImporter = false

    public init() {}

    /// A phone on its side: there the panel is at the left instead of the bottom.
    private var isWide: Bool { verticalSizeClass == .compact }

    public var body: some View {
        GeometryReader { screen in
            ZStack(alignment: .topTrailing) {
                MolecularView(appState: appState, port: port, free: free(on: screen))
                    .ignoresSafeArea()
                MarksView(appState: appState, port: port)
                    .ignoresSafeArea()

                if isWide { wide(screen.size.height) } else { tall(screen.size.height) }

                StructureMenu(appState: appState, showFileImporter: $showFileImporter, isWide: isWide)
                    .padding(.trailing, 14)
                    .padding(.top, 6)

                if let loading = appState.loading { loadingCard(loading) }
            }
            .onPreferenceChange(Covered.self) { [$covered] in $covered.wrappedValue = $0 }
        }
        .ignoresSafeArea(.keyboard)
        .background(Color(hex: appState.settings.backgroundTheme.colorHex).ignoresSafeArea())
        .preferredColorScheme(appState.settings.backgroundTheme.isDark ? .dark : .light) // So that the clock can be read.
        .animation(.easeInOut(duration: 0.2), value: appState.settings.focusedIndex)
        .animation(.easeInOut(duration: 0.2), value: appState.message)
        .animation(.easeInOut(duration: 0.2), value: appState.isMenuOpen)
        .task(id: appState.message) { await dismissLater(appState.message) }
        .sheet(isPresented: $appState.showFetchDialog) { FetchPdbSheet(appState: appState) }
        .sheet(isPresented: $appState.showAnnotationSheet) { AnnotationsAndNotesSheet(appState: appState) }
        .sheet(isPresented: $appState.showSettingsSheet) { SettingsAndInspectorSheet(appState: appState) }
        // All files can be picked: the system does not know the endings .pdb and .ent.
        .fileImporter(isPresented: $showFileImporter, allowedContentTypes: [.data]) { result in
            switch result {
            case .success(let url): appState.open(url)
            case .failure: appState.report("The file could not be opened.")
            }
        }
    }

    // MARK: - Where everything is

    private func tall(_ height: CGFloat) -> some View {
        VStack(spacing: 8) {
            VStack(alignment: .leading, spacing: 8) {
                badge
                cards
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.leading, 14)
            .padding(.trailing, 68) // The menu is there.
            Spacer(minLength: 0)
            panel(maxHeight: min(appState.isExtraSettingsExpanded ? 440 : 310, height * 0.62))
                .frame(maxWidth: 600)
                .padding(.horizontal, 12)
        }
        .padding(.vertical, 8)
    }

    private func wide(_ height: CGFloat) -> some View {
        HStack(alignment: .top, spacing: 10) {
            VStack(alignment: .leading, spacing: 8) {
                badge
                if !appState.isPanelOpen { Spacer(minLength: 0) }
                panel(maxHeight: height - 60)
            }
            .frame(width: 330, alignment: .leading)
            VStack(alignment: .leading, spacing: 8) { cards }
                .padding(.top, appState.isMenuOpen ? 46 : 0) // Below the row of buttons.
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.leading, 8)
        .padding(.trailing, 68)
        .padding(.vertical, 8)
    }

    private func free(on screen: GeometryProxy) -> Box? {
        guard let badge = covered[.badge], let panel = covered[.panel] else { return nil }
        let width = screen.size.width + screen.safeAreaInsets.leading + screen.safeAreaInsets.trailing
        let height = screen.size.height + screen.safeAreaInsets.top + screen.safeAreaInsets.bottom
        let card = covered[.card]?.maxY ?? 0
        if isWide {
            return Box(
                left: appState.isPanelOpen ? Float(panel.maxX) : 0, top: Float(card),
                right: Float(covered[.menu]?.minX ?? width), bottom: appState.isPanelOpen ? Float(height) : Float(panel.minY)
            )
        }
        return Box(left: 0, top: Float(max(badge.maxY, card)), right: Float(width), bottom: Float(panel.minY))
    }

    // MARK: - Parts

    private var badge: some View {
        HStack(spacing: 6) {
            Text("⬢")
                .font(.system(size: 16, weight: .bold))
                .foregroundColor(SwiftMolTheme.cyan400)
                .accessibilityHidden(true)
            Text("SwiftMol")
                .font(.system(size: 14, weight: .bold))
                .foregroundColor(.white)
            Text(appState.molecule.id)
                .font(SwiftMolTheme.monoFont(size: 11, weight: .semibold))
                .foregroundColor(SwiftMolTheme.cyan400)
                .lineLimit(1)
                .truncationMode(.middle)
                .padding(.horizontal, 6)
                .padding(.vertical, 2)
                .background(SwiftMolTheme.cyan500.opacity(0.2))
                .clipShape(RoundedRectangle(cornerRadius: 6))
        }
        .padding(.horizontal, 10)
        .frame(height: 40)
        .framed(SwiftMolTheme.slate900.opacity(0.88), radius: 12)
        .covers(.badge)
    }

    @ViewBuilder private var cards: some View {
        if let atom = appState.focusedAtom {
            AtomFocusCardView(appState: appState, atom: atom)
                .covers(.card)
                .transition(.move(edge: .top).combined(with: .opacity))
        }
        if let message = appState.message, appState.loading == nil {
            toast(message)
                .transition(.opacity)
        }
    }

    private func toast(_ message: Message) -> some View {
        HStack(spacing: 4) {
            Text(message.text)
                .font(.system(size: 12, weight: .medium))
                .foregroundColor(.white)
                .fixedSize(horizontal: false, vertical: true)
            Button("OK") { appState.dismissMessage() }
                .font(.system(size: 12, weight: .bold))
                .foregroundColor(SwiftMolTheme.cyan400)
                .frame(width: 44, height: 40)
        }
        .padding(.leading, 14)
        .framed(SwiftMolTheme.slate800, border: message.isProblem ? SwiftMolTheme.rose500 : SwiftMolTheme.cyan400.opacity(0.6), radius: 10)
    }

    /// Good news goes away by itself. Problems stay until they are confirmed.
    private func dismissLater(_ message: Message?) async {
        guard let message else { return }
        UIAccessibility.post(notification: .announcement, argument: message.text)
        if message.isProblem { return }
        try? await Task.sleep(nanoseconds: 4_000_000_000)
        if !Task.isCancelled { appState.dismissMessage() }
    }

    private func panel(maxHeight: CGFloat) -> some View {
        Group {
            if appState.isPanelOpen {
                ControlPanel(appState: appState, maxHeight: maxHeight)
            } else {
                PanelCapsule(appState: appState)
            }
        }
        .covers(.panel)
        .transition(.move(edge: .bottom).combined(with: .opacity))
    }

    private func loadingCard(_ text: String) -> some View {
        VStack(spacing: 14) {
            ProgressView()
                .tint(SwiftMolTheme.cyan400)
                .scaleEffect(1.25)
            Text(text)
                .font(.system(size: 13, weight: .medium))
                .foregroundColor(.white)
                .multilineTextAlignment(.center)
            Button("Cancel") { appState.cancelLoading() }
                .font(.system(size: 13, weight: .bold))
                .foregroundColor(SwiftMolTheme.cyan400)
                .frame(minWidth: 88, minHeight: 40)
        }
        .padding(.horizontal, 24)
        .padding(.top, 24)
        .padding(.bottom, 10)
        .framed(SwiftMolTheme.slate900, border: SwiftMolTheme.cyan400, radius: 16)
        .padding(24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Color.black.opacity(0.55).ignoresSafeArea())
    }
}

/// The menu at the top right.
private struct StructureMenu: View {
    @ObservedObject var appState: AppState
    @Binding var showFileImporter: Bool
    let isWide: Bool

    private var hasLabels: Bool { !appState.labels.isEmpty }

    var body: some View {
        Group {
            if isWide {
                HStack(spacing: 0) {
                    if appState.isMenuOpen { items }
                    toggle
                }
            } else {
                VStack(spacing: 0) {
                    toggle
                    if appState.isMenuOpen { items }
                }
            }
        }
        .framed(SwiftMolTheme.slate900.opacity(0.92), border: hasLabels ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate700, radius: 14)
        .animation(.easeInOut(duration: 0.2), value: appState.isMenuOpen)
    }

    private var toggle: some View {
        button(appState.isMenuOpen ? "xmark" : "ellipsis", SwiftMolTheme.cyan400, "Quick Actions & Tools", turned: !appState.isMenuOpen) {
            appState.isMenuOpen.toggle()
        }
        .covers(.menu)
    }

    @ViewBuilder private var items: some View {
        button("pencil", hasLabels ? SwiftMolTheme.cyan400 : .white, "Annotations & 3D Labels") { open { appState.showAnnotationSheet = true } }
        button("folder", SwiftMolTheme.cyan400, "Load Local PDB") { open { showFileImporter = true } }
        button("icloud.and.arrow.down", .white, "Fetch PDB") { open { appState.showFetchDialog = true } }
        Menu {
            ForEach(Array(SampleMolecules.samples.enumerated()), id: \.element.id) { index, sample in
                Button { open { appState.loadSample(index) } } label: {
                    if index == appState.sampleIndex { Label(sample.name, systemImage: "checkmark") } else { Text(sample.name) }
                }
            }
        } label: {
            icon("list.bullet", .white)
        }
        .accessibilityLabel("Sample Molecules")
        button("arrow.triangle.2.circlepath", appState.autoSpin ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate400, "Auto-Spin") { appState.autoSpin.toggle() }
            .accessibilityAddTraits(appState.autoSpin ? .isSelected : [])
        button("arrow.counterclockwise", SwiftMolTheme.slate300, "Reset Camera") { appState.resetView() }
        button("slider.horizontal.3", SwiftMolTheme.slate300, "Inspector") { open { appState.showSettingsSheet = true } }
    }

    private func open(_ what: () -> Void) {
        appState.isMenuOpen = false
        what()
    }

    private func icon(_ name: String, _ color: Color, turned: Bool = false) -> some View {
        Image(systemName: name)
            .rotationEffect(.degrees(turned ? 90 : 0))
            .font(.system(size: 16, weight: .semibold))
            .foregroundColor(color)
            .frame(width: 44, height: 44)
            .contentShape(Rectangle())
    }

    private func button(_ name: String, _ color: Color, _ label: String, turned: Bool = false, action: @escaping () -> Void) -> some View {
        Button(action: action) { icon(name, color, turned: turned) }
            .buttonStyle(.plain)
            .accessibilityLabel(label)
    }
}
