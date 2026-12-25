import SwiftUI
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

/// How the structure is shown.
struct ControlPanel: View {
    @ObservedObject var appState: AppState
    let maxHeight: CGFloat

    var body: some View {
        ScrollView(.vertical, showsIndicators: false) {
            VStack(alignment: .leading, spacing: 10) {
                header
                metrics
                VStack(alignment: .leading, spacing: 5) {
                    SwiftMolTheme.sectionHeader("REPRESENTATION")
                    ChipRow(values: Representation.allCases, chosen: $appState.settings.representation) { $0.displayName }
                }
                VStack(alignment: .leading, spacing: 5) {
                    HStack(spacing: 6) {
                        ViewThatFits(in: .horizontal) {
                            SwiftMolTheme.sectionHeader("COLOR & STRUCTURE")
                            SwiftMolTheme.sectionHeader("COLOR")
                        }
                        .lineLimit(1)
                        Spacer(minLength: 0)
                        hideChip("Side chains", $appState.settings.filterSideChains)
                        hideChip("Waters", $appState.settings.filterWaters)
                    }
                    ChipRow(
                        values: ColorScheme.allCases, chosen: $appState.settings.colorScheme, accent: SwiftMolTheme.violet300, fill: SwiftMolTheme.violet500
                    ) { $0.displayName }
                }
                more
            }
            .padding(14)
        }
        .frame(maxHeight: maxHeight)
        .fixedSize(horizontal: false, vertical: true)
        .framed(SwiftMolTheme.slate900.opacity(0.94), radius: 18)
        .shadow(color: .black.opacity(0.45), radius: 12, x: 0, y: 4)
    }

    private var header: some View {
        Button {
            withAnimation(.spring(response: 0.32, dampingFraction: 0.85)) { appState.isPanelOpen = false }
        } label: {
            HStack {
                Text(appState.molecule.title)
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(.white)
                    .lineLimit(1)
                Spacer()
                Image(systemName: "chevron.down")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(SwiftMolTheme.cyan400)
            }
            .frame(minHeight: 28)
            .contentShape(Rectangle().inset(by: -8))
        }
        .buttonStyle(.plain)
        .accessibilityHint("Closes the panel")
    }

    private var metrics: some View {
        let molecule = appState.molecule
        return ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                pill("Atoms", molecule.totalAtoms.formatted())
                pill("Bonds", molecule.totalBonds.formatted())
                pill("Chains", "\(molecule.totalChains)")
                if !molecule.formula.isEmpty { pill("Formula", molecule.formula) }
                if molecule.molecularWeight > 0 { pill("MW", "\(Int(molecule.molecularWeight).formatted()) Da") }
            }
        }
    }

    private func pill(_ label: String, _ value: String) -> some View {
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
        .framed(SwiftMolTheme.slate800)
        .accessibilityElement(children: .combine)
    }

    /// On means that it is shown.
    private func hideChip(_ title: String, _ isHidden: Binding<Bool>) -> some View {
        Chip(title: title, icon: isHidden.wrappedValue ? "eye.slash" : "eye", isOn: !isHidden.wrappedValue) { isHidden.wrappedValue.toggle() }
    }

    private var more: some View {
        VStack(alignment: .leading, spacing: 0) {
            Button {
                withAnimation(.easeInOut(duration: 0.2)) { appState.isExtraSettingsExpanded.toggle() }
            } label: {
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
                .frame(minHeight: 40)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            if appState.isExtraSettingsExpanded {
                VStack(alignment: .leading, spacing: 6) {
                    Divider().background(SwiftMolTheme.slate700)
                    row("Highlight Disulfide Bridges (S-S)", "Shows them in gold", $appState.settings.highlightDisulfides)
                    row("Global Polar Contacts (H-Bonds)", "Hydrogen bonds of the backbone and the side chains", $appState.settings.showPolarContacts)
                    row("Strip Hydrogens", "Hides hydrogen atoms for a cleaner overview", $appState.settings.filterHydrogens)
                    row("Strip Ligands / Heteroatoms", "Hides ligands, ions and cofactors", $appState.settings.filterLigands)
                    row("Depth Cueing (Distance Fog)", "What is farther away fades out", $appState.depthCueing)
                    SwiftMolTheme.sectionHeader("BACKGROUND CANVAS THEME")
                        .padding(.top, 6)
                    ChipRow(values: BackgroundTheme.allCases, chosen: $appState.settings.backgroundTheme) { $0.displayName }
                }
                .padding(.bottom, 8)
            }
        }
        .padding(.horizontal, 10)
        .framed(SwiftMolTheme.slate800, radius: 10)
    }

    private func row(_ title: String, _ detail: String, _ isOn: Binding<Bool>) -> some View {
        Toggle(isOn: isOn) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(.white)
                Text(detail)
                    .font(.system(size: 11))
                    .foregroundColor(SwiftMolTheme.slate400)
            }
        }
        .tint(SwiftMolTheme.cyan500)
        .padding(.vertical, 2)
        .padding(.trailing, 2)
    }
}

/// What is left of the panel when it is closed.
struct PanelCapsule: View {
    @ObservedObject var appState: AppState

    var body: some View {
        Button {
            withAnimation(.spring(response: 0.32, dampingFraction: 0.85)) { appState.isPanelOpen = true }
        } label: {
            HStack(spacing: 6) {
                Text("⬢ \(appState.molecule.id)")
                    .font(SwiftMolTheme.monoFont(size: 12, weight: .bold))
                    .foregroundColor(SwiftMolTheme.cyan400)
                    .lineLimit(1)
                    .truncationMode(.middle)
                Text("• \(appState.molecule.totalAtoms.formatted()) atoms")
                    .foregroundColor(.white)
                    .fixedSize()
                Text("• \(appState.settings.representation.displayName)")
                    .foregroundColor(SwiftMolTheme.slate400)
                    .fixedSize()
                Image(systemName: "chevron.up")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(SwiftMolTheme.cyan400)
                    .padding(.leading, 2)
            }
            .font(.system(size: 11, weight: .medium))
            .padding(.horizontal, 14)
            .frame(minHeight: 44)
            .framed(SwiftMolTheme.slate900.opacity(0.90), border: SwiftMolTheme.cyan400.opacity(0.6), radius: 22)
            .shadow(color: .black.opacity(0.4), radius: 8, x: 0, y: 3)
        }
        .buttonStyle(.plain)
        .accessibilityHint("Opens the panel")
    }
}
