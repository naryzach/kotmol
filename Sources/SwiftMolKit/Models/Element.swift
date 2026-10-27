import Foundation
#if canImport(UIKit)
import UIKit
#endif
#if canImport(SwiftUI)
import SwiftUI
#endif

public struct Element: Codable, Equatable, Hashable, Sendable {
    public let symbol: String
    public let name: String
    public let atomicNumber: Int
    public let colorHex: Int64
    public let vdwRadius: Float
    public let covRadius: Float
    public let mass: Float

    public init(
        symbol: String,
        name: String,
        atomicNumber: Int,
        colorHex: Int64,
        vdwRadius: Float,
        covRadius: Float,
        mass: Float
    ) {
        self.symbol = symbol
        self.name = name
        self.atomicNumber = atomicNumber
        self.colorHex = colorHex
        self.vdwRadius = vdwRadius
        self.covRadius = covRadius
        self.mass = mass
    }

    public var red: Float {
        Float((colorHex >> 16) & 0xFF) / 255.0
    }

    public var green: Float {
        Float((colorHex >> 8) & 0xFF) / 255.0
    }

    public var blue: Float {
        Float(colorHex & 0xFF) / 255.0
    }

    #if canImport(UIKit)
    public var uiColor: UIColor {
        UIColor(red: CGFloat(red), green: CGFloat(green), blue: CGFloat(blue), alpha: 1.0)
    }
    #endif

    #if canImport(SwiftUI)
    public var swiftUIColor: Color {
        Color(red: Double(red), green: Double(green), blue: Double(blue))
    }
    #endif

    public static let hydrogen = Element(symbol: "H", name: "Hydrogen", atomicNumber: 1, colorHex: 0xFFFFFF, vdwRadius: 1.20, covRadius: 0.31, mass: 1.008)
    public static let carbon = Element(symbol: "C", name: "Carbon", atomicNumber: 6, colorHex: 0x475569, vdwRadius: 1.70, covRadius: 0.76, mass: 12.011)
    public static let nitrogen = Element(symbol: "N", name: "Nitrogen", atomicNumber: 7, colorHex: 0x3B82F6, vdwRadius: 1.55, covRadius: 0.71, mass: 14.007)
    public static let oxygen = Element(symbol: "O", name: "Oxygen", atomicNumber: 8, colorHex: 0xEF4444, vdwRadius: 1.52, covRadius: 0.66, mass: 15.999)
    public static let fluorine = Element(symbol: "F", name: "Fluorine", atomicNumber: 9, colorHex: 0x10B981, vdwRadius: 1.47, covRadius: 0.57, mass: 18.998)
    public static let sodium = Element(symbol: "NA", name: "Sodium", atomicNumber: 11, colorHex: 0x9333EA, vdwRadius: 2.27, covRadius: 1.66, mass: 22.990)
    public static let magnesium = Element(symbol: "MG", name: "Magnesium", atomicNumber: 12, colorHex: 0x15803D, vdwRadius: 1.73, covRadius: 1.41, mass: 24.305)
    public static let phosphorus = Element(symbol: "P", name: "Phosphorus", atomicNumber: 15, colorHex: 0xF97316, vdwRadius: 1.80, covRadius: 1.07, mass: 30.974)
    public static let sulfur = Element(symbol: "S", name: "Sulfur", atomicNumber: 16, colorHex: 0xEAB308, vdwRadius: 1.80, covRadius: 1.05, mass: 32.065)
    public static let chlorine = Element(symbol: "CL", name: "Chlorine", atomicNumber: 17, colorHex: 0x22C55E, vdwRadius: 1.75, covRadius: 1.02, mass: 35.453)
    public static let potassium = Element(symbol: "K", name: "Potassium", atomicNumber: 19, colorHex: 0x7E22CE, vdwRadius: 2.75, covRadius: 2.03, mass: 39.098)
    public static let calcium = Element(symbol: "CA", name: "Calcium", atomicNumber: 20, colorHex: 0x64748B, vdwRadius: 2.31, covRadius: 1.76, mass: 40.078)
    public static let iron = Element(symbol: "FE", name: "Iron", atomicNumber: 26, colorHex: 0xD97706, vdwRadius: 2.00, covRadius: 1.32, mass: 55.845)
    public static let zinc = Element(symbol: "ZN", name: "Zinc", atomicNumber: 30, colorHex: 0x7C3AED, vdwRadius: 1.39, covRadius: 1.22, mass: 65.380)
    public static let bromine = Element(symbol: "BR", name: "Bromine", atomicNumber: 35, colorHex: 0x991B1B, vdwRadius: 1.85, covRadius: 1.20, mass: 79.904)
    public static let iodine = Element(symbol: "I", name: "Iodine", atomicNumber: 53, colorHex: 0x581C87, vdwRadius: 1.98, covRadius: 1.39, mass: 126.904)
    public static let unknown = Element(symbol: "X", name: "Unknown", atomicNumber: 0, colorHex: 0xEC4899, vdwRadius: 1.50, covRadius: 0.80, mass: 0.0)

    public static let registry: [String: Element] = {
        let list = [
            hydrogen, carbon, nitrogen, oxygen, fluorine, sodium, magnesium,
            phosphorus, sulfur, chlorine, potassium, calcium, iron, zinc, bromine, iodine
        ]
        var dict: [String: Element] = [:]
        for el in list {
            dict[el.symbol.uppercased()] = el
        }
        return dict
    }()

    public static func fromSymbol(_ symbol: String) -> Element {
        let clean = symbol.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return registry[clean] ?? unknown
    }
}
