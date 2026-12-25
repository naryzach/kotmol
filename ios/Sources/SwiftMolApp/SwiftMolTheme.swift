import SwiftUI

public enum SwiftMolTheme {
    // Tailwind Slate palette (exact match to Android KotMol Theme.kt)
    public static let slate950 = Color(hex: 0x0B0F19)
    public static let slate900 = Color(hex: 0x0F172A)
    public static let slate800 = Color(hex: 0x1E293B)
    public static let slate700 = Color(hex: 0x334155)
    public static let slate600 = Color(hex: 0x475569)
    public static let slate500 = Color(hex: 0x64748B)
    public static let slate400 = Color(hex: 0x94A3B8)
    public static let slate300 = Color(hex: 0xCBD5E1)
    public static let slate100 = Color(hex: 0xF1F5F9)

    // Scientific Accent Palette
    public static let cyan400 = Color(hex: 0x22D3EE)
    public static let cyan500 = Color(hex: 0x06B6D4)
    public static let violet500 = Color(hex: 0x8B5CF6)
    public static let violet300 = Color(hex: 0xC084FC)
    public static let amber500 = Color(hex: 0xF59E0B)
    public static let emerald500 = Color(hex: 0x10B981)
    public static let rose500 = Color(hex: 0xF43F5E)
    public static let disulfideGold = Color(hex: 0xFDE047)
    public static let disulfideBorder = Color(hex: 0xEAB308)

    // Reusable Typography Helpers
    public static func sectionHeader(_ text: String) -> some View {
        Text(text.uppercased())
            .font(.system(size: 10, weight: .bold))
            .tracking(1.0)
            .foregroundColor(slate400)
    }

    public static func monoFont(size: CGFloat, weight: Font.Weight = .semibold) -> Font {
        .system(size: size, weight: weight, design: .monospaced)
    }
}

public extension Color {
    init(hex: Int64, alpha: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(red: r, green: g, blue: b, opacity: alpha)
    }
}
