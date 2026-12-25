import SwiftUI
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

public struct AtomFocusCardView: View {
    @ObservedObject var appState: AppState
    let atom: Atom
    var onQuickPinTapped: () -> Void
    var onCloseTapped: () -> Void

    public var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            // Refined header row preventing "+ Pin" button truncation (parity with Android 9605896)
            HStack(alignment: .center, spacing: 8) {
                HStack(alignment: .center, spacing: 8) {
                    Text("🎯")
                        .font(.system(size: 14))

                    VStack(alignment: .leading, spacing: 1) {
                        Text("\(atom.resName) \(atom.resSeq) • Atom #\(atom.serial) (\(atom.name))")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(.white)
                            .lineLimit(1)
                            .truncationMode(.tail)

                        HStack(spacing: 4) {
                            Text("Element \(atom.element.name) (\(atom.element.symbol)) • Chain \(atom.chainId)")
                                .font(SwiftMolTheme.monoFont(size: 10, weight: .medium))
                                .foregroundColor(SwiftMolTheme.cyan400)
                                .lineLimit(1)
                                .truncationMode(.tail)

                            if atom.isHelix {
                                Text("α")
                                    .font(.system(size: 9, weight: .bold))
                                    .foregroundColor(SwiftMolTheme.rose500)
                                    .padding(.horizontal, 4)
                                    .padding(.vertical, 1)
                                    .background(SwiftMolTheme.rose500.opacity(0.2))
                                    .clipShape(Capsule())
                            } else if atom.isSheet {
                                Text("β")
                                    .font(.system(size: 9, weight: .bold))
                                    .foregroundColor(SwiftMolTheme.amber500)
                                    .padding(.horizontal, 4)
                                    .padding(.vertical, 1)
                                    .background(SwiftMolTheme.amber500.opacity(0.2))
                                    .clipShape(Capsule())
                            }
                        }
                    }
                    .frame(minWidth: 0, maxWidth: .infinity, alignment: .leading)
                }
                .layoutPriority(0)

                HStack(spacing: 5) {
                    // One-tap "+ Pin" button guaranteed never to truncate
                    Button(action: onQuickPinTapped) {
                        Text("+ Pin")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundColor(SwiftMolTheme.cyan400)
                            .lineLimit(1)
                            .fixedSize(horizontal: true, vertical: false)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(SwiftMolTheme.cyan500.opacity(0.25))
                            .overlay(
                                RoundedRectangle(cornerRadius: 6)
                                    .stroke(SwiftMolTheme.cyan400.opacity(0.6), lineWidth: 1)
                            )
                            .clipShape(RoundedRectangle(cornerRadius: 6))
                    }
                    .buttonStyle(.plain)

                    // Exit Focus "✕"
                    Button(action: onCloseTapped) {
                        Image(systemName: "xmark")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(SwiftMolTheme.slate400)
                            .frame(width: 26, height: 26)
                            .background(SwiftMolTheme.slate800.opacity(0.8))
                            .clipShape(Circle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Exit Focus")
                }
                .fixedSize(horizontal: true, vertical: false)
                .layoutPriority(1)
            }

            // Compact coordinates & B-factor telemetry line
            HStack(spacing: 10) {
                Text(String(format: "XYZ (%.1f, %.1f, %.1f)", atom.x, atom.y, atom.z))
                Text("•")
                    .foregroundColor(SwiftMolTheme.slate600)
                Text(String(format: "B %.1f Å²", atom.tempFactor))
                    .foregroundColor(SwiftMolTheme.amber500)
                Text("•")
                    .foregroundColor(SwiftMolTheme.slate600)
                Text(String(format: "Occ %.2f", atom.occupancy))
            }
            .font(SwiftMolTheme.monoFont(size: 9.5, weight: .medium))
            .foregroundColor(SwiftMolTheme.slate400)
            .lineLimit(1)

            // Hydrogen Bonding Row (OxideMol / KotMol parity)
            if !appState.focusedHBondPairs.isEmpty {
                HStack(spacing: 6) {
                    Button(action: {
                        appState.showFocusedHBonds.toggle()
                    }) {
                        Text(appState.showFocusedHBonds
                             ? "⚡ H-Bonds (\(appState.focusedHBondPairs.count))"
                             : "⚡ H-Bonds (Off)")
                            .font(.system(size: 10, weight: .bold))
                            .foregroundColor(appState.showFocusedHBonds ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate400)
                            .lineLimit(1)
                            .fixedSize(horizontal: true, vertical: false)
                            .padding(.horizontal, 7)
                            .padding(.vertical, 3)
                            .background(appState.showFocusedHBonds ? SwiftMolTheme.cyan400.opacity(0.20) : SwiftMolTheme.slate800)
                            .overlay(
                                RoundedRectangle(cornerRadius: 6)
                                    .stroke(appState.showFocusedHBonds ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate600, lineWidth: 1)
                            )
                            .clipShape(RoundedRectangle(cornerRadius: 6))
                    }
                    .buttonStyle(.plain)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            ForEach(appState.focusedHBondPairs) { pair in
                                let isAtomAFocusedRes = (pair.atomA.chainId == atom.chainId && pair.atomA.resSeq == atom.resSeq)
                                let thisAtom = isAtomAFocusedRes ? pair.atomA : pair.atomB
                                let otherAtom = isAtomAFocusedRes ? pair.atomB : pair.atomA

                                Text("\(thisAtom.name)⋯\(otherAtom.resName) \(otherAtom.resSeq) (\(otherAtom.name)) \(String(format: "%.2f", pair.distance)) Å")
                                    .font(SwiftMolTheme.monoFont(size: 9.5, weight: .medium))
                                    .foregroundColor(SwiftMolTheme.slate300)
                                    .padding(.horizontal, 5)
                                    .padding(.vertical, 2.5)
                                    .background(SwiftMolTheme.slate800.opacity(0.75))
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 4)
                                            .stroke(SwiftMolTheme.slate600, lineWidth: 0.5)
                                    )
                                    .clipShape(RoundedRectangle(cornerRadius: 4))
                            }
                        }
                    }
                }
            } else {
                Text("No polar contacts / H-bonds detected within 3.6 Å")
                    .font(SwiftMolTheme.monoFont(size: 9.5, weight: .regular))
                    .foregroundColor(SwiftMolTheme.slate500)
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 9)
        .background(
            RoundedRectangle(cornerRadius: 14)
                .fill(SwiftMolTheme.slate900.opacity(0.95))
                .shadow(color: .black.opacity(0.45), radius: 10, x: 0, y: 4)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 14)
                .stroke(SwiftMolTheme.cyan400.opacity(0.85), lineWidth: 1)
        )
    }
}
