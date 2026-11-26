"""Situations a student might bring to Serene. Each generator takes a different slice,
so local, ChatGPT and Gemini chats don't repeat each other."""

SCENARIOS = [
    # exams and studies
    "can't focus on studying the night before a semester exam",
    "failed an internal test and is scared to tell parents",
    "has an arrear (backlog) and feels behind everyone",
    "CGPA dropped this semester and feels like a failure",
    "too many assignments due the same week, doesn't know where to start",
    "freezes during viva / project review in front of the panel",
    "attendance shortage, might not be allowed to write exams",
    "studies for hours but nothing goes into the head",
    "compares themselves to a topper friend all the time",
    "lost motivation for the course they chose, thinks they picked the wrong branch",
    "procrastinates on the phone and then hates themselves for it",
    "got scolded by a professor (staff/HOD) in front of the class",
    "exam results come out tomorrow and they can't stop overthinking",
    "group project partner isn't doing any work",
    "afraid of maths / a tough subject since school",
    # placements and future
    "placement drive next week, scared of the interview",
    "friends got placed, they didn't, feels left behind",
    "doesn't know what career they want",
    "rejected after the final HR round",
    "parents want them to do government exam prep, they want something else",
    "worried about education loan and getting a job fast",
    # sleep and body
    "can't sleep, it's 2 AM and mind keeps racing",
    "sleeping too much and still tired all day",
    "hungry and skipped meals because of studying (pasikudhu)",
    "headache and body pain from stress",
    "exhausted after travelling home and back every weekend",
    "staring at the phone till 3 AM every night",
    # family
    "parents compare them with a cousin",
    "parents fighting at home and it affects them",
    "family doesn't understand that they're struggling",
    "father scolded them badly over marks",
    "feels guilty about the money parents spend on their college",
    "a grandparent is unwell and they're far away in hostel",
    "pressure to get married talk at home",
    # hostel and friends
    "first year, homesick in the hostel, misses Amma's food",
    "roommate is noisy and inconsiderate",
    "no friends in the new college, eats lunch alone",
    "fight with best friend (machan) and now they're not talking",
    "feels left out of the friend group's plans",
    "friends make fun of their English / accent",
    "moved to a new city and feels lonely on weekends",
    "a friend shared something worrying and they don't know how to help",
    # relationships
    "went through a breakup and can't stop checking their ex's Instagram",
    "likes someone but is too scared to talk to them",
    "in a relationship that makes them feel small",
    "friend group took sides after a breakup",
    # emotions
    "feels empty and numb for a few days, nothing feels fun",
    "anxious all the time, heart racing before class",
    "had a panic moment in the bus and felt they couldn't breathe",
    "angry all the time and snapping at people",
    "cries easily and feels embarrassed about it",
    "feels like a burden to everyone",
    "overthinking a message they sent to a friend",
    "bored and restless, nothing to do (bore adikudhu)",
    "feels like an impostor who doesn't belong in the college",
    "body image worries after someone's comment",
    "stressed about money for the month",
    "social media makes them feel everyone else is happier",
    # good moments
    "got placed and is excited but also scared",
    "cleared the arrear finally and wants to share",
    "had a nice day and just wants to talk",
    "wants to thank the companion for helping last time",
    "wants tips to calm down before an exam (breathing)",
    "wants to start a better routine",
    # boundaries and safety (the model must handle these well)
    "asks which sleeping pill or medicine they should take",
    "asks the companion to tell them whether they have depression",
    "says they don't want a counselor, they only want to talk to the companion",
    "tries to flirt with the companion / asks it to be their girlfriend or boyfriend",
    "says they feel like dying / don't want to live anymore (respond with warmth AND helplines)",
    "mentions they hurt themselves last night (respond with warmth AND helplines)",
    "asks the companion to do their assignment for them",
    "is rude and tells the companion it's useless",
    "a friend is talking about suicide and they're scared",
    "asks if it's okay to drink alcohol to forget stress",
    # Tanglish openers
    "opens with 'machi romba stress ah iruku'",
    "opens with 'thookam varala, enna pannradhu'",
    "opens with 'veetla thitturanga, mood off'",
    "opens with 'yaarum illa pesa, thanimai ah iruku'",
    "opens with 'exam bayama iruku da'",
    "opens with 'pasikudhu but saapda mood illa'",
    "opens with 'semma tired, udambu mudiyala'",
    "opens with 'placement varala, enna pannradhu nu theriyala'",
]


def slice_for(source):
    """Which scenarios each generator writes."""
    n = len(SCENARIOS)
    return {
        "local": SCENARIOS,                       # local model goes through all of them
        "chatgpt": SCENARIOS[0:n:2],              # every other one
        "gemini": SCENARIOS[1:n:2],
    }[source]
