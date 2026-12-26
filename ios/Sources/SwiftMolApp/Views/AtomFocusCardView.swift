import SwiftUI
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

/// Tells about the atom that is looked at.
public struct AtomFocusCardView: View {
    @ObservedObject var appState: AppState
    let atom: Atom

    public var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .center, spacing: 8) {
                VStack(alignment: .leading, spacing: 1) {
                    Text("\(atom.residueLabel) • Atom #\(String(atom.serial)) (\(atom.name))")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(.white)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                    HStack(spacing: 4) {
                        Text("\(atom.element.name) (\(atom.element.symbol)) • Chain \(atom.chainId)")
                            .font(SwiftMolTheme.monoFont(size: 10, weight: .medium))
                            .foregroundColor(SwiftMolTheme.cyan400)
                            .lineLimit(1)
                        if atom.isHelix { structureTag("α", "In a helix", SwiftMolTheme.rose500) }
                        if atom.isSheet { structureTag("β", "In a sheet", SwiftMolTheme.amber500) }
                    }
                }
                .frame(minWidth: 0, maxWidth: .infinity, alignment: .leading)

                Button { appState.quickPin(atom) } label: {
                    Text("+ Pin")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(SwiftMolTheme.cyan400)
                        .fixedSize()
                        .padding(.horizontal, 10)
                        .frame(height: 32)
                        .framed(SwiftMolTheme.cyan500.opacity(0.25), border: SwiftMolTheme.cyan400.opacity(0.6))
                        .contentShape(Rectangle().inset(by: -6))
                }
                .buttonStyle(.plain)

                Button { appState.focus(on: nil) } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(SwiftMolTheme.slate300)
                        .frame(width: 32, height: 32)
                        .background(SwiftMolTheme.slate800.opacity(0.8))
                        .clipShape(Circle())
                        .contentShape(Rectangle().inset(by: -6))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Exit Focus")
            }

            telemetry
            hydrogenBonds
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 9)
        .framed(SwiftMolTheme.slate900.opacity(0.95), border: SwiftMolTheme.cyan400.opacity(0.85), radius: 14)
        .shadow(color: .black.opacity(0.45), radius: 10, x: 0, y: 4)
    }

    private func structureTag(_ letter: String, _ meaning: String, _ color: Color) -> some View {
        Text(letter)
            .font(.system(size: 9, weight: .bold))
            .foregroundColor(color)
            .padding(.horizontal, 4)
            .padding(.vertical, 1)
            .background(color.opacity(0.2))
            .clipShape(Capsule())
            .accessibilityLabel(meaning)
    }

    /// The coordinates are those of the file.
    private var telemetry: some View {
        let place = appState.molecule.placeInFile(atom)
        let dot = Text("  •  ").foregroundColor(SwiftMolTheme.slate600)
        return (
            Text(String(format: "XYZ (%.1f, %.1f, %.1f)", place.x, place.y, place.z)) + dot
                + Text(String(format: "B %.1f Å²", atom.tempFactor)).foregroundColor(SwiftMolTheme.amber500) + dot
                + Text(String(format: "Occ %.2f", atom.occupancy))
        )
        .font(SwiftMolTheme.monoFont(size: 10, weight: .medium))
        .foregroundColor(SwiftMolTheme.slate400)
        .lineLimit(1)
        .minimumScaleFactor(0.7)
    }

    @ViewBuilder private var hydrogenBonds: some View {
        if appState.focusedPairs.isEmpty {
            Text("No hydrogen bonds within 3.6 Å")
                .font(SwiftMolTheme.monoFont(size: 10, weight: .regular))
                .foregroundColor(SwiftMolTheme.slate400)
        } else {
            HStack(spacing: 6) {
                Chip(title: "H-Bonds (\(appState.focusedPairs.count))", icon: appState.showFocusedHBonds ? "eye" : "eye.slash", isOn: appState.showFocusedHBonds) {
                    appState.showFocusedHBonds.toggle()
                }
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(appState.focusedPairs) { pair in
                            Text("\(pair.atomA.name)⋯\(appState.molecule.residueName(of: pair.atomB)) (\(pair.atomB.name)) \(String(format: "%.2f", pair.distance)) Å")
                                .font(SwiftMolTheme.monoFont(size: 10, weight: .medium))
                                .foregroundColor(SwiftMolTheme.slate300)
                                .padding(.horizontal, 6)
                                .padding(.vertical, 4)
                                .framed(SwiftMolTheme.slate800.opacity(0.75), border: SwiftMolTheme.slate600, radius: 4, line: 0.5)
                        }
                    }
                }
            }
        }
    }
}
