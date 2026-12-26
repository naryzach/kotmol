import SwiftUI
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

/// What is written over the structure: pins, labels, and the hydrogen bonds of the atom that is looked at.
struct MarksView: View {
    @ObservedObject var appState: AppState
    @ObservedObject var port: ViewPort

    var body: some View {
        Canvas { context, size in draw(context, size) }
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }

    private func draw(_ context: GraphicsContext, _ size: CGSize) {
        guard let view = port.view, let drawing = port.drawing, drawing.molecule === appState.molecule else { return }
        let free = port.free ?? Box(left: 0, top: 0, right: Float(size.width), bottom: Float(size.height))
        var room = Room(Box(left: free.left + 3, top: free.top + 3, right: free.right - 3, bottom: free.bottom - 3))

        let bonds = appState.showFocusedHBonds ? hydrogenBonds(view) : []
        for bond in bonds { line(context, bond.from, bond.to) }
        if let focus = appState.settings.focusedIndex, let spot = view.project(drawing.molecule.atoms[focus].place) {
            let radius = CGFloat(drawing.radius(of: focus, at: spot, in: view)) + 4
            context.stroke(circle(CGFloat(spot.x), CGFloat(spot.y), radius), with: .color(SwiftMolTheme.cyan400), lineWidth: 2)
        }

        // The pins come first, then the distances, then the other labels from front to back.
        for pin in appState.labels where pin.isPin {
            guard let spot = view.project(pin.place) else { continue }
            let color = Color(hex: pin.colorHex)
            let text = Text("📍 ").font(.system(size: 10)) + Text(pin.text).font(.system(size: 11, weight: .bold)).foregroundColor(.white)
                + Text("\n\(pin.detail ?? "")").font(SwiftMolTheme.monoFont(size: 10)).foregroundColor(color)
            tag(context, text, at: spot, color, &room, line: 1.5)
        }
        for bond in bonds {
            let text = Text(String(format: "%.2f Å", bond.distance)).font(SwiftMolTheme.monoFont(size: 10)).foregroundColor(.white)
            tag(context, text, at: bond.middle, SwiftMolTheme.cyan400.opacity(0.85), &room, shifts: [0, -20, 20])
        }
        let others = appState.labels.filter { !$0.isPin }.compactMap { label in view.project(label.place).map { (label, $0) } }
        for (label, spot) in others.sorted(by: { $0.1.depth < $1.1.depth }) {
            if room.isFull { break }
            // All letters are equally wide, so there is no need to measure each of thousands of labels.
            let width = Float(label.text.count) * 6.7 + 12
            guard let box = room.place(x: spot.x, y: spot.y, width: width, height: 19) else { continue }
            let isKey = label.colorHex != 0x22D3EE
            let text = Text(label.text).font(SwiftMolTheme.monoFont(size: 11, weight: .semibold)).foregroundColor(isKey ? SwiftMolTheme.disulfideGold : .white)
            frame(context, box, isKey ? SwiftMolTheme.disulfideBorder : SwiftMolTheme.cyan400.opacity(0.65), 1)
            context.draw(text, at: CGPoint(x: CGFloat(box.left + box.right) / 2, y: CGFloat(box.top + box.bottom) / 2))
        }
    }

    private struct BondOnScreen {
        let from: Spot
        let to: Spot
        let distance: Float

        var middle: Spot { Spot(x: (from.x + to.x) / 2, y: (from.y + to.y) / 2, depth: from.depth) }
    }

    private func hydrogenBonds(_ view: Projection) -> [BondOnScreen] {
        appState.focusedPairs.compactMap { pair in
            guard let a = view.project(pair.atomA.place), let b = view.project(pair.atomB.place) else { return nil }
            return BondOnScreen(from: a, to: b, distance: pair.distance)
        }
    }

    private func circle(_ x: CGFloat, _ y: CGFloat, _ radius: CGFloat) -> Path {
        Path(ellipseIn: CGRect(x: x - radius, y: y - radius, width: radius * 2, height: radius * 2))
    }

    private func line(_ context: GraphicsContext, _ a: Spot, _ b: Spot) {
        let from = CGPoint(x: CGFloat(a.x), y: CGFloat(a.y)), to = CGPoint(x: CGFloat(b.x), y: CGFloat(b.y))
        let path = Path { $0.addLines([from, to]) }
        context.stroke(path, with: .color(SwiftMolTheme.cyan400), style: StrokeStyle(lineWidth: 2.2, lineCap: .round, dash: [7, 5]))
        for point in [from, to] { context.fill(circle(point.x, point.y, 3.5), with: .color(SwiftMolTheme.cyan400)) }
    }

    private func frame(_ context: GraphicsContext, _ box: Box, _ color: Color, _ line: CGFloat) {
        let rect = CGRect(x: CGFloat(box.left), y: CGFloat(box.top), width: CGFloat(box.right - box.left), height: CGFloat(box.bottom - box.top))
        let shape = Path(roundedRect: rect, cornerRadius: 6)
        context.fill(shape, with: .color(SwiftMolTheme.slate950.opacity(0.88)))
        context.stroke(shape, with: .color(color), lineWidth: line)
    }

    /// Writes a text at a spot, or a little above or below it when that place is taken.
    private func tag(
        _ context: GraphicsContext, _ text: Text, at spot: Spot, _ color: Color, _ room: inout Room, line: CGFloat = 1, shifts: [Float] = [-26, 26, -62, 62]
    ) {
        let resolved = context.resolve(text)
        let size = resolved.measure(in: CGSize(width: 190, height: 60))
        for shift in shifts {
            guard let box = room.place(x: spot.x, y: spot.y + shift, width: Float(size.width) + 12, height: Float(size.height) + 5) else { continue }
            frame(context, box, color, line)
            context.draw(resolved, in: CGRect(x: CGFloat(box.left) + 6, y: CGFloat(box.top) + 2.5, width: size.width, height: size.height))
            return
        }
    }
}
