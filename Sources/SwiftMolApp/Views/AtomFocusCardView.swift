import SwiftUI
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

public struct AtomFocusCardView: View {
    @ObservedObject var appState: AppState
    let atom: Atom
    var onAnnotateTapped: () -> Void

    public var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            // Header: Element symbol badge, Name, Residue, Close button
            HStack(alignment: .center, spacing: 12) {
                ZStack {
                    Circle()
                        .fill(atom.element.swiftUIColor)
                        .frame(width: 44, height: 44)
                        .shadow(color: atom.element.swiftUIColor.opacity(0.4), radius: 6, x: 0, y: 2)

                    Text(atom.element.symbol)
                        .font(.system(size: 18, weight: .bold, design: .rounded))
                        .foregroundColor(atom.element.symbol == "H" ? .black : .white)
                }

                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text("\(atom.element.name) (\(atom.name))")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundColor(.white)

                        Text("#\(atom.serial)")
                            .font(.system(size: 12, weight: .medium, design: .monospaced))
                            .foregroundColor(.gray)
                    }

                    HStack(spacing: 6) {
                        Text("\(atom.resName) \(atom.resSeq) • Chain \(atom.chainId)")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(.cyan)

                        if atom.isHelix {
                            Text("α-Helix")
                                .font(.system(size: 10, weight: .bold))
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(Color.purple.opacity(0.4))
                                .foregroundColor(.purple)
                                .clipShape(Capsule())
                        } else if atom.isSheet {
                            Text("β-Sheet")
                                .font(.system(size: 10, weight: .bold))
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(Color.yellow.opacity(0.4))
                                .foregroundColor(.yellow)
                                .clipShape(Capsule())
                        }
                    }
                }

                Spacer()

                Button(action: {
                    appState.clearAtomFocus()
                }) {
                    Image(systemName: "xmark.circle.fill")
                        .font(.system(size: 24))
                        .foregroundColor(.gray)
                }
            }

            Divider()
                .background(Color.gray.opacity(0.3))

            // Metrics Grid: Coordinates, B-Factor, Occupancy
            HStack(spacing: 16) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("COORDINATES")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundColor(.gray)
                    Text(String(format: "X: %.2f  Y: %.2f  Z: %.2f", atom.x, atom.y, atom.z))
                        .font(.system(size: 12, weight: .medium, design: .monospaced))
                        .foregroundColor(.white)
                }

                Spacer()

                VStack(alignment: .leading, spacing: 2) {
                    Text("B-FACTOR")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundColor(.gray)
                    Text(String(format: "%.2f Å²", atom.tempFactor))
                        .font(.system(size: 12, weight: .medium, design: .monospaced))
                        .foregroundColor(.yellow)
                }

                VStack(alignment: .leading, spacing: 2) {
                    Text("OCCUPANCY")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundColor(.gray)
                    Text(String(format: "%.2f", atom.occupancy))
                        .font(.system(size: 12, weight: .medium, design: .monospaced))
                        .foregroundColor(.white)
                }
            }

            // OxideMol-style Hydrogen Bonds / Local Contacts Table
            if !appState.focusedHBonds.isEmpty {
                VStack(alignment: .leading, spacing: 4) {
                    Text("POLAR CONTACTS / H-BONDS (\(appState.focusedHBonds.count))")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundColor(.cyan)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(appState.focusedHBonds) { bond in
                                HStack(spacing: 6) {
                                    Circle()
                                        .fill(Color.cyan)
                                        .frame(width: 8, height: 8)

                                    Text("\(bond.atomB.resName)\(bond.atomB.resSeq):\(bond.atomB.name)")
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundColor(.white)

                                    Text(String(format: "%.2f Å", bond.distance))
                                        .font(.system(size: 11, weight: .bold, design: .monospaced))
                                        .foregroundColor(.cyan)
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5)
                                .background(Color.cyan.opacity(0.15))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 8)
                                        .stroke(Color.cyan.opacity(0.3), lineWidth: 1)
                                )
                                .clipShape(RoundedRectangle(cornerRadius: 8))
                            }
                        }
                    }
                }
            }

            // Action Buttons
            HStack(spacing: 12) {
                Button(action: onAnnotateTapped) {
                    Label("Annotate Residue", systemImage: "pencil.circle")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                        .background(Color.blue)
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                }

                Button(action: {
                    appState.clearAtomFocus()
                }) {
                    Text("Done")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 18)
                        .padding(.vertical, 8)
                        .background(Color.gray.opacity(0.3))
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                }
            }
        }
        .padding(16)
        .background(
            RoundedRectangle(cornerRadius: 16)
                .fill(Color(red: 0.08, green: 0.11, blue: 0.16).opacity(0.95))
                .shadow(color: .black.opacity(0.5), radius: 12, x: 0, y: 4)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 16)
                .stroke(Color.white.opacity(0.15), lineWidth: 1)
        )
        .padding(.horizontal, 16)
    }
}
