// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "SwiftMol",
    platforms: [
        .iOS(.v16),
        .macOS(.v13)
    ],
    products: [
        .library(name: "SwiftMolKit", targets: ["SwiftMolKit"])
    ],
    targets: [
        .target(
            name: "SwiftMolKit",
            path: "Sources/SwiftMolKit"
        ),
        .testTarget(
            name: "SwiftMolKitTests",
            dependencies: ["SwiftMolKit"],
            path: "Tests/SwiftMolKitTests"
        )
    ]
)
