import Foundation

@main struct LearningContractCheck {
    static func main() throws {
        let data=try Data(contentsOf:URL(fileURLWithPath:CommandLine.arguments[1]))
        let examples=try JSONDecoder().decode([String:JSONValue].self,from:data)
        let decoder=JSONDecoder()
        var count=0
        for (key,value) in examples {
            let body=try JSONEncoder().encode(value)
            if key.hasPrefix("library-") {_ = try decoder.decode(LearningPage<LearningSummary>.self,from:body)}
            else if key.hasPrefix("lesson-") {_ = try decoder.decode(LearningLesson.self,from:body)}
            else if key.hasPrefix("cards-") {_ = try decoder.decode(LearningPage<LearningCard>.self,from:body)}
            else if key.hasPrefix("daily-") {_ = try decoder.decode(LearningDaily.self,from:body)}
            else if key.hasPrefix("run-") {_ = try decoder.decode(LearningRun.self,from:body)}
            else {_ = try decoder.decode(LearningReviewState.self,from:body)}
            count+=1
        }
        precondition(count==16)
        print("Learning API contract: all 16 shared fixtures decode with production iOS models.")
    }
}
private enum JSONValue:Codable {
    case object([String:JSONValue]),array([JSONValue]),string(String),number(Double),bool(Bool),null
    init(from decoder:Decoder)throws {
        let c=try decoder.singleValueContainer()
        if c.decodeNil(){self = .null}
        else if let x=try? c.decode(Bool.self){self = .bool(x)}
        else if let x=try? c.decode(Double.self){self = .number(x)}
        else if let x=try? c.decode(String.self){self = .string(x)}
        else if let x=try? c.decode([JSONValue].self){self = .array(x)}
        else {self = .object(try c.decode([String:JSONValue].self))}
    }
    func encode(to encoder:Encoder)throws {
        var c=encoder.singleValueContainer()
        switch self {
        case .null:try c.encodeNil()
        case .object(let v):try c.encode(v)
        case .array(let v):try c.encode(v)
        case .string(let v):try c.encode(v)
        case .number(let v):try c.encode(v)
        case .bool(let v):try c.encode(v)
        }
    }
}
