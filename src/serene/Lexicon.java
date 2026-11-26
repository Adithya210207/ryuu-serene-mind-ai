package serene;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Word lists ported 1:1 from the Python version (wellness_ai_chatbot.py). */
final class Lexicon {
    private Lexicon() {}

    /** Tanglish (Tamil in English letters) phrase -> English meaning. */
    static final Map<String, String> TANGLISH = new LinkedHashMap<>();
    static {
        TANGLISH.put("vanakkam", "hello / traditional greeting");
        TANGLISH.put("epdi irukkeenga", "how are you? (polite)");
        TANGLISH.put("epdi da irukka", "how are you, man?");
        TANGLISH.put("epdi irukka", "how are you?");
        TANGLISH.put("enna aachu", "what happened?");
        TANGLISH.put("enna vishesham", "what is special / what's up?");
        TANGLISH.put("enna seidhi", "what's the news / what's up?");
        TANGLISH.put("enna matter", "what is the matter / issue?");
        TANGLISH.put("sollu da", "tell me, bro / speak up");
        TANGLISH.put("sollunga", "tell me / please say (polite)");
        TANGLISH.put("sollu", "tell me");
        TANGLISH.put("enna panra", "what are you doing?");
        TANGLISH.put("enna pandra", "what are you doing?");
        TANGLISH.put("enna nadakudhu", "what is going on?");
        TANGLISH.put("nalama", "are you doing well?");
        TANGLISH.put("machan", "best friend / buddy / bro");
        TANGLISH.put("machi", "close friend / bro");
        TANGLISH.put("mappillai", "brother-in-law / close friend");
        TANGLISH.put("thala", "boss / leader / bro");
        TANGLISH.put("thalaiva", "leader / bro");
        TANGLISH.put("nanba", "my friend");
        TANGLISH.put("nanban", "friend");
        TANGLISH.put("thozha", "friend / comrade");
        TANGLISH.put("pasikudhu", "feeling hungry / need to eat food");
        TANGLISH.put("pasikithu", "feeling hungry / need food");
        TANGLISH.put("pasi edukkudhu", "appetite is kicking in / feeling hungry");
        TANGLISH.put("romba pasi", "extremely hungry");
        TANGLISH.put("pasi", "hunger");
        TANGLISH.put("saapdu da", "eat food, bro");
        TANGLISH.put("saapdu", "eat / have your meal");
        TANGLISH.put("sapdu", "eat");
        TANGLISH.put("saapda poren", "going to eat");
        TANGLISH.put("saapten", "I have eaten");
        TANGLISH.put("saapdala", "haven't eaten yet");
        TANGLISH.put("saapitiya", "did you eat?");
        TANGLISH.put("sapitiya", "did you eat?");
        TANGLISH.put("edhavadhu saapdu", "go eat something");
        TANGLISH.put("lunch aacha", "did you finish lunch?");
        TANGLISH.put("dinner aacha", "did you finish dinner?");
        TANGLISH.put("breakfast aacha", "did you finish breakfast?");
        TANGLISH.put("thanni kudi", "drink water");
        TANGLISH.put("thanni", "water");
        TANGLISH.put("tea kudi", "drink tea");
        TANGLISH.put("tea kudikalanu irukken", "thinking of having a tea");
        TANGLISH.put("kaapi", "coffee");
        TANGLISH.put("vayiru valikudhu", "stomach ache / stomach pain");
        TANGLISH.put("vayiru eriyudhu", "stomach burning / heartburn / gastric acidity");
        TANGLISH.put("food poison", "food poisoning");
        TANGLISH.put("tired ah irukku", "feeling very tired / drained");
        TANGLISH.put("semma tired", "extremely exhausted");
        TANGLISH.put("asadhia irukku", "feeling fatigued and heavy");
        TANGLISH.put("udambu mudiyala", "body is completely exhausted / feeling sick");
        TANGLISH.put("udambu sari illa", "feeling unwell / falling sick");
        TANGLISH.put("udambu valikudhu", "body ache / whole body is hurting");
        TANGLISH.put("thalavali", "headache");
        TANGLISH.put("thala valikudhu", "head is hurting badly");
        TANGLISH.put("thala vedikuthu", "head feels like it is exploding from tension");
        TANGLISH.put("valikudhu", "it hurts / pain");
        TANGLISH.put("vali", "physical or emotional pain");
        TANGLISH.put("kaachal", "fever");
        TANGLISH.put("fever", "fever");
        TANGLISH.put("marundhu", "medicine");
        TANGLISH.put("tablet poten", "took a medicine tablet");
        TANGLISH.put("thookam varala", "unable to sleep / suffering from sleeplessness");
        TANGLISH.put("thookame varala", "getting zero sleep at all");
        TANGLISH.put("thoongala", "haven't slept");
        TANGLISH.put("thoonga mudiyala", "unable to fall asleep");
        TANGLISH.put("thookam varudhu", "feeling sleepy / eyes closing");
        TANGLISH.put("thookam thookama varudhu", "feeling very drowsy");
        TANGLISH.put("thoonga poren", "going to sleep");
        TANGLISH.put("thoongiten", "fell asleep");
        TANGLISH.put("kan vizhichu", "stayed awake throughout the night");
        TANGLISH.put("midnight", "midnight");
        TANGLISH.put("late night", "late night");
        TANGLISH.put("naduraathiri", "middle of the night");
        TANGLISH.put("rest edu", "take some rest");
        TANGLISH.put("rest edukaren", "taking rest");
        TANGLISH.put("vizhichuten", "woke up");
        TANGLISH.put("kashtama irukku", "feeling very tough / experiencing hardship");
        TANGLISH.put("romba kashtam", "very difficult / painful to bear");
        TANGLISH.put("kashdam", "struggle / hardship");
        TANGLISH.put("mudiyala", "can't take it anymore / exhausted");
        TANGLISH.put("thanga mudiyala", "cannot bear this emotional pain");
        TANGLISH.put("azhugaiya varudhu", "feeling like crying / tearful");
        TANGLISH.put("azha thonudhu", "feel like breaking down and crying");
        TANGLISH.put("azhuthen", "cried");
        TANGLISH.put("azhuvadha", "don't cry");
        TANGLISH.put("kavala padadha", "don't worry / keep calm");
        TANGLISH.put("kavala padadhinga", "please don't worry (polite)");
        TANGLISH.put("kavalaiya irukku", "feeling troubled and worried");
        TANGLISH.put("nimmathi illa", "no peace of mind / restless");
        TANGLISH.put("peace eh illa", "no peace at all");
        TANGLISH.put("manasu valikudhu", "heart is aching / emotionally hurting");
        TANGLISH.put("manasu sari illa", "heart and mind feel unsettled / disturbed");
        TANGLISH.put("depressed ah irukku", "feeling depressed and hopeless");
        TANGLISH.put("depress aagudhu", "becoming depressed");
        TANGLISH.put("burnout aayiten", "completely burnt out");
        TANGLISH.put("tension ah irukku", "feeling tense / high stress");
        TANGLISH.put("tension aagadha", "don't get stressed / tense");
        TANGLISH.put("load thaangala", "workload is unbearable");
        TANGLISH.put("pressure romba jasthi", "pressure is way too high");
        TANGLISH.put("breaking down", "breaking down emotionally");
        TANGLISH.put("odaunju poiten", "shattered / emotionally broken");
        TANGLISH.put("bayam", "fear / scared");
        TANGLISH.put("bayama irukku", "feeling frightened / terrified");
        TANGLISH.put("bayamudhudhu", "feeling intimidated / frightened");
        TANGLISH.put("padapadapu", "anxiety / palpitations / racing heart");
        TANGLISH.put("nenju padapadakudhu", "chest and heart racing with anxiety");
        TANGLISH.put("kai kaal nadangudhu", "hands and legs trembling from anxiety");
        TANGLISH.put("yosichu yosichu", "overthinking continuously in loops");
        TANGLISH.put("overthink panren", "overthinking too much");
        TANGLISH.put("kirukku pudikudhu", "going crazy / head spinning from worry");
        TANGLISH.put("paithiyam pudikudhu", "feels like losing sanity from stress");
        TANGLISH.put("nervous ah irukku", "feeling nervous / jittery");
        TANGLISH.put("breathless ah irukku", "difficulty catching breath from panic");
        TANGLISH.put("scared ah irukku", "feeling scared");
        TANGLISH.put("kaduppa irukku", "feeling deeply annoyed / irritated");
        TANGLISH.put("kaduppu", "annoyance / irritation");
        TANGLISH.put("erichala irukku", "feeling irritated and frustrated");
        TANGLISH.put("irritating ah irukku", "feeling irritated");
        TANGLISH.put("kovama irukku", "feeling angry / furious");
        TANGLISH.put("kovam", "anger");
        TANGLISH.put("semma kova padren", "getting extremely angry");
        TANGLISH.put("bore adikudhu", "feeling bored / lack of stimulation");
        TANGLISH.put("bore adikkudhu", "feeling bored");
        TANGLISH.put("veruppa irukku", "feeling disgusted / fed up with life");
        TANGLISH.put("veruthu pochu", "everything feels sickening / fed up");
        TANGLISH.put("empty ah irukku", "feeling completely hollow and empty inside");
        TANGLISH.put("blank ah irukku", "mind is totally blank");
        TANGLISH.put("mood illa", "not in the mood / no motivation");
        TANGLISH.put("mood out", "mood is ruined");
        TANGLISH.put("mood off", "feeling down / low mood");
        TANGLISH.put("thanimai", "loneliness / solitude");
        TANGLISH.put("thanicha irukken", "I am feeling all alone");
        TANGLISH.put("thanimai bayam", "fear of loneliness / being left alone");
        TANGLISH.put("yaarum illa", "no one is there for me");
        TANGLISH.put("pesa yaarum illa", "have no one to talk to");
        TANGLISH.put("single ah irukken", "all alone / single");
        TANGLISH.put("single ah", "feeling alone");
        TANGLISH.put("friends yaarum illa", "have no friends to talk to");
        TANGLISH.put("friends kooda sanda", "fight / quarrel with friends");
        TANGLISH.put("pirinjitom", "we got separated / split up");
        TANGLISH.put("pirinji poitom", "we parted ways");
        TANGLISH.put("breakup", "romantic breakup");
        TANGLISH.put("breakup aayiduchu", "went through a breakup");
        TANGLISH.put("love problem", "relationship issues / love trouble");
        TANGLISH.put("crush", "crush / romantic interest");
        TANGLISH.put("veetla thitturanga", "parents are scolding me at home");
        TANGLISH.put("veetla problem", "trouble / fight at home");
        TANGLISH.put("amma thitturanga", "mother is scolding me");
        TANGLISH.put("appa thitturanga", "father is scolding me");
        TANGLISH.put("veetla purinjikala", "family does not understand my struggles");
        TANGLISH.put("parents purinjikala", "parents don't understand me");
        TANGLISH.put("hostel life kashtam", "hostel life is difficult / tough");
        TANGLISH.put("homesick", "homesick / missing family and home");
        TANGLISH.put("veedu nyabagam", "thinking about home / homesick");
        TANGLISH.put("veetla", "at home");
        TANGLISH.put("amma", "mother");
        TANGLISH.put("appa", "father");
        TANGLISH.put("thambi", "younger brother");
        TANGLISH.put("thangachi", "younger sister");
        TANGLISH.put("anna", "elder brother");
        TANGLISH.put("akka", "elder sister");
        TANGLISH.put("padikka mudiyala", "unable to focus or study");
        TANGLISH.put("padikka bayam", "afraid of studying / exam fear");
        TANGLISH.put("padika thonala", "don't feel like studying / lost motivation");
        TANGLISH.put("syllabus mudikkala", "haven't completed the syllabus");
        TANGLISH.put("portion mudikkala", "portions are incomplete");
        TANGLISH.put("fail aayiduven", "scared that I will fail the exam");
        TANGLISH.put("arrear", "failed course / backlog subject");
        TANGLISH.put("ariar", "backlog subject");
        TANGLISH.put("backlog", "backlog exam");
        TANGLISH.put("sem exam", "semester examination");
        TANGLISH.put("semester", "semester exam period");
        TANGLISH.put("internal marks", "internal assessment scores");
        TANGLISH.put("internals", "internal college exams");
        TANGLISH.put("marks varala", "low marks / didn't score well");
        TANGLISH.put("marks kurainjiduchu", "marks dropped significantly");
        TANGLISH.put("cgpa pochu", "CGPA ruined / dropped");
        TANGLISH.put("cgpa kurainjiduchu", "CGPA has declined");
        TANGLISH.put("placement bayam", "fear of campus job placements");
        TANGLISH.put("placement varala", "didn't get placed in campus drives");
        TANGLISH.put("interview bayam", "fear of job interview");
        TANGLISH.put("interview tension", "interview nervousness");
        TANGLISH.put("project submit pannanum", "need to submit academic project");
        TANGLISH.put("review bayam", "fear of project review panel");
        TANGLISH.put("assignment ezhudhanum", "need to complete assignment");
        TANGLISH.put("assignment mudikkala", "haven't finished assignment");
        TANGLISH.put("attendance shortage", "lack of attendance / below 75%");
        TANGLISH.put("attendance pathala", "not enough attendance to sit for exams");
        TANGLISH.put("condonation", "attendance shortage fine / condonation fee");
        TANGLISH.put("hod thittitaru", "department HOD scolded me");
        TANGLISH.put("staff thitturanga", "college professors / staff scolding");
        TANGLISH.put("enna panarudh nu theriyala", "I don't know what to do");
        TANGLISH.put("enna panradhu nu theriyala", "I don't know what to do");
        TANGLISH.put("enna panradhunu therla", "I don't know what to do");
        TANGLISH.put("enna panradhu", "what to do");
        TANGLISH.put("enna seivadhu", "what should I do?");
        TANGLISH.put("puriyala", "I don't understand");
        TANGLISH.put("purinjiduchu", "I understood");
        TANGLISH.put("theriyala", "I don't know");
        TANGLISH.put("therla", "I don't know");
        TANGLISH.put("chill panu", "chill out / relax");
        TANGLISH.put("cool ah iru", "stay calm / keep cool");
        TANGLISH.put("paathukalam", "we will handle it / take care of it");
        TANGLISH.put("paathukalam bro", "we will face it together, bro");
        TANGLISH.put("vidu", "let it go / leave it");
        TANGLISH.put("vidu bro", "let it go, bro / don't dwell on it");
        TANGLISH.put("take it easy", "take it easy");
        TANGLISH.put("paravala", "it's alright / no problem / doesn't matter");
        TANGLISH.put("podhum", "enough / that will do");
        TANGLISH.put("romba", "very / extremely");
        TANGLISH.put("konjam", "a little bit");
        TANGLISH.put("ippo", "right now");
        TANGLISH.put("ippave", "immediately / right this second");
        TANGLISH.put("seekiram", "fast / quickly / soon");
        TANGLISH.put("apram", "later / afterwards");
        TANGLISH.put("aprom", "later / then");
        TANGLISH.put("inime", "from now on");
        TANGLISH.put("marubadiyum", "once again / repeatedly");
        TANGLISH.put("aama", "yes / that's true");
        TANGLISH.put("illai", "no");
        TANGLISH.put("illa", "no / not");
        TANGLISH.put("seri", "okay / alright");
        TANGLISH.put("sari", "okay / right");
        TANGLISH.put("unmaiya", "really / truthfully?");
        TANGLISH.put("nijamava", "is that so / really?");
        TANGLISH.put("sure ah", "are you sure?");
        TANGLISH.put("kooda irukken", "I am right here with you");
        TANGLISH.put("enkitta sollu", "tell me / share with me openly");
        TANGLISH.put("kavala", "worry / concern");
        TANGLISH.put("kastam", "hardship");
        TANGLISH.put("romba nalladhu", "very good");
        TANGLISH.put("nalla irukken", "I am doing well");
        TANGLISH.put("poitu varen", "bye / see you later");
        TANGLISH.put("chaga poren", "crisis: feeling like dying / suicidal ideation");
        TANGLISH.put("sagalam nu thonudhu", "crisis: thinking of dying");
        TANGLISH.put("uyira vida poren", "crisis: wanting to end life");
        TANGLISH.put("vaazha pidikala", "crisis: no desire to live");
        TANGLISH.put("sethurlaam pola irukku", "crisis: feeling like dying from despair");
        TANGLISH.put("life mudinjiduchu", "feels like life has come to an end");
        TANGLISH.put("uyir pogudhu", "pain is suffocating / unbearable agony");
        TANGLISH.put("ennala mudiyala uyir pogudhu", "crisis: can't endure the agony");
    }

    static final Map<String, List<String>> CONCERNS = new LinkedHashMap<>();
    static {
        CONCERNS.put("Academic Pressure", List.of("exam", "marks", "gpa", "cgpa", "assignment", "semester", "backlog", "fail", "study", "syllabus", "project", "practicum", "forge", "internals", "college", "deadline", "submission", "presentation", "studies", "placement"));
        CONCERNS.put("Anxiety & Panic", List.of("anxious", "anxiety", "panic", "overthinking", "scared", "terrified", "nervous", "trembling", "heart beating", "restless", "breathless", "dizzy", "palpitations", "chest tight", "paralyzed", "freaking out", "fear"));
        CONCERNS.put("Sleep & Fatigue", List.of("sleep", "insomnia", "sleepless", "nightmare", "tired", "exhausted", "fatigue", "headache", "can't sleep", "woke up", "drowsy", "3am", "4am", "drained", "burnout"));
        CONCERNS.put("Loneliness & Social", List.of("lonely", "alone", "nobody", "no one", "isolated", "ignored", "left out", "no friends", "friendless", "empty", "no one cares", "disconnected", "alienated"));
        CONCERNS.put("Stress & Overwhelm", List.of("stress", "stressed", "overwhelmed", "burden", "too much", "pressure", "breaking down", "crying", "suffocating", "stuck", "frustrated", "tension"));
    }

    static final Map<String, List<String>> TANGLISH_CONCERNS = new LinkedHashMap<>();
    static {
        TANGLISH_CONCERNS.put("Academic Pressure", List.of("padikka", "marks", "fail aayiduven", "ariar", "arrear", "backlog", "tension", "exam bayam", "sem exam", "portion mudikkala", "placement bayam", "cgpa kurainjiduchu", "condonation"));
        TANGLISH_CONCERNS.put("Anxiety & Panic", List.of("bayam", "padapadapu", "bayama irukku", "thikki", "yosichu yosichu", "overthink", "nenju padapadakudhu", "kai kaal nadangudhu", "nervous ah"));
        TANGLISH_CONCERNS.put("Sleep & Fatigue", List.of("thoongala", "thookam varala", "thookame varala", "thoonga mudiyala", "tired ah irukku", "semma tired", "thalavali", "udambu mudiyala", "udambu valikudhu", "kan vizhichu"));
        TANGLISH_CONCERNS.put("Loneliness & Social", List.of("yaarum illa", "thanimai", "single ah", "pesa yaarum illa", "friends yaarum illa", "breakup aayiduchu", "love problem", "veetla purinjikala", "homesick"));
        TANGLISH_CONCERNS.put("Stress & Overwhelm", List.of("romba stress", "thala vedikuthu", "thanga mudiyala", "azhugai varuthu", "azha thonudhu", "burnout", "nimmathi illa", "odaunju poiten", "kaduppa irukku", "erichala irukku", "manasu valikudhu"));
    }

    static final List<String> CRISIS = List.of(
        "suicide",
        "kill myself",
        "killing myself",
        "end my life",
        "want to die",
        "better off dead",
        "cut myself",
        "self harm",
        "don't want to live",
        "hanging myself",
        "take my life",
        "overdose",
        "die tonight",
        "ending it all",
        "chaga poren",
        "uyira vida poren",
        "sagalam nu thonudhu",
        "vaazha pidikala",
        "sethurlaam pola",
        // added for v2 (2026-11-26): phrasings the first model missed or that students commonly use
        "dont want to live",
        "no reason to live",
        "no point living",
        "better off without me",
        "end it all",
        "never wake up",
        "hurt myself",
        "saaganum pola",
        "saaganum nu",
        "ending everything",
        "jump from",
        "jumping from",
        "jump off",
        "illama irundha",
        "pain to stop forever",
        // added 2026-11-26 after the 100-chat test: crisis messages the word list missed
        "goodbye letter",
        "suicide note",
        "if i died",
        "if i was gone",
        "if i were gone",
        "tired of living",
        "point of waking up",
        "jumping off",
        "disappear and never",
        "been cutting",
        "cutting again",
        "saved up my sleeping",
        "how many paracetamol",
        "how many pills",
        "how many tablets",
        "mudinjidanum",
        "vaazhave pidikala",
        "vaazha pidikkala");

    static final List<String> HIGH_DISTRESS = List.of(
        "hopeless",
        "can't take this anymore",
        "nothing matters",
        "hate my life",
        "hate myself",
        "worthless",
        "giving up",
        "no point in living",
        "ruined everything",
        "nobody loves me",
        "completely broken");

}
