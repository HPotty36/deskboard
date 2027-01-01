package dev.deskboard.data

/** 경기 데이터의 영어 팀 이름을 팬들이 흔히 부르는 짧은 한글 이름으로 바꾼다. 표에 없으면 영어 그대로 둔다. */
fun teamName(english: String): String = TEAMS[english] ?: english

private val TEAMS = mapOf(
    // 프리미어리그
    "Arsenal" to "아스널", "Aston Villa" to "빌라", "AFC Bournemouth" to "본머스", "Bournemouth" to "본머스",
    "Brentford" to "브렌트퍼드", "Brighton & Hove Albion" to "브라이턴", "Burnley" to "번리", "Chelsea" to "첼시",
    "Crystal Palace" to "팰리스", "Everton" to "에버턴", "Fulham" to "풀럼", "Ipswich Town" to "입스위치",
    "Leeds United" to "리즈", "Leicester City" to "레스터", "Liverpool" to "리버풀", "Manchester City" to "맨시티",
    "Manchester United" to "맨유", "Newcastle United" to "뉴캐슬", "Nottingham Forest" to "노팅엄", "Southampton" to "사우샘프턴",
    "Sunderland" to "선덜랜드", "Tottenham Hotspur" to "토트넘", "West Ham United" to "웨스트햄",
    "Wolverhampton Wanderers" to "울버햄프턴", "Sheffield United" to "셰필드", "Luton Town" to "루턴",
    "West Bromwich Albion" to "웨스트브롬", "Norwich City" to "노리치", "Watford" to "왓퍼드", "Middlesbrough" to "미들즈브러",
    "Coventry City" to "코번트리", "Hull City" to "헐 시티",
    // 라리가
    "Real Madrid" to "레알 마드리드", "Barcelona" to "바르셀로나", "Atlético Madrid" to "아틀레티코", "Atletico Madrid" to "아틀레티코",
    "Athletic Club" to "아틀레틱", "Real Sociedad" to "소시에다드", "Real Betis" to "베티스", "Villarreal" to "비야레알",
    "Valencia" to "발렌시아", "Sevilla" to "세비야", "Girona" to "지로나", "Celta Vigo" to "셀타", "Osasuna" to "오사수나",
    "Mallorca" to "마요르카", "Getafe" to "헤타페", "Rayo Vallecano" to "라요", "Alavés" to "알라베스", "Alaves" to "알라베스",
    "Espanyol" to "에스파뇰", "Levante" to "레반테", "Elche" to "엘체", "Real Oviedo" to "오비에도", "Las Palmas" to "라스팔마스",
    "Leganés" to "레가네스", "Leganes" to "레가네스", "Real Valladolid" to "바야돌리드", "Granada" to "그라나다",
    "Cádiz" to "카디스", "Almería" to "알메리아",
    // 챔피언스리그에서 자주 만나는 팀
    "Bayern Munich" to "바이에른", "Borussia Dortmund" to "도르트문트", "Bayer Leverkusen" to "레버쿠젠", "RB Leipzig" to "라이프치히",
    "Eintracht Frankfurt" to "프랑크푸르트", "VfB Stuttgart" to "슈투트가르트", "Paris Saint-Germain" to "PSG", "Marseille" to "마르세유",
    "AS Monaco" to "모나코", "Lille" to "릴", "Lyon" to "리옹", "Internazionale" to "인테르", "Inter Milan" to "인테르",
    "AC Milan" to "밀란", "Juventus" to "유벤투스", "Napoli" to "나폴리", "Atalanta" to "아탈란타", "AS Roma" to "로마",
    "Lazio" to "라치오", "Benfica" to "벤피카", "FC Porto" to "포르투", "Sporting CP" to "스포르팅", "Ajax Amsterdam" to "아약스",
    "PSV Eindhoven" to "PSV", "Feyenoord Rotterdam" to "페예노르트", "Celtic" to "셀틱", "Rangers" to "레인저스",
    "Club Brugge" to "브뤼허", "Galatasaray" to "갈라타사라이", "Fenerbahce" to "페네르바흐체", "Shakhtar Donetsk" to "샤흐타르",
    "Red Bull Salzburg" to "잘츠부르크", "FC Copenhagen" to "코펜하겐", "Olympiacos" to "올림피아코스",
    // MLB
    "Atlanta Braves" to "브레이브스", "New York Mets" to "메츠", "Philadelphia Phillies" to "필리스", "Miami Marlins" to "말린스",
    "Washington Nationals" to "내셔널스", "Los Angeles Dodgers" to "다저스", "San Diego Padres" to "파드리스",
    "San Francisco Giants" to "자이언츠", "Arizona Diamondbacks" to "디백스", "Colorado Rockies" to "로키스",
    "Chicago Cubs" to "컵스", "Milwaukee Brewers" to "브루어스", "St. Louis Cardinals" to "카디널스", "Cincinnati Reds" to "레즈",
    "Pittsburgh Pirates" to "파이리츠", "New York Yankees" to "양키스", "Boston Red Sox" to "레드삭스", "Toronto Blue Jays" to "블루제이스",
    "Baltimore Orioles" to "오리올스", "Tampa Bay Rays" to "레이스", "Cleveland Guardians" to "가디언스", "Detroit Tigers" to "타이거스",
    "Kansas City Royals" to "로열스", "Minnesota Twins" to "트윈스", "Chicago White Sox" to "화이트삭스", "Houston Astros" to "애스트로스",
    "Texas Rangers" to "레인저스", "Seattle Mariners" to "매리너스", "Los Angeles Angels" to "에인절스", "Athletics" to "애슬레틱스",
    "Oakland Athletics" to "애슬레틱스",
    // NBA
    "Atlanta Hawks" to "호크스", "Boston Celtics" to "셀틱스", "Brooklyn Nets" to "네츠", "Charlotte Hornets" to "호네츠",
    "Chicago Bulls" to "불스", "Cleveland Cavaliers" to "캐벌리어스", "Dallas Mavericks" to "매버릭스", "Denver Nuggets" to "너기츠",
    "Detroit Pistons" to "피스톤스", "Golden State Warriors" to "워리어스", "Houston Rockets" to "로키츠", "Indiana Pacers" to "페이서스",
    "LA Clippers" to "클리퍼스", "Los Angeles Clippers" to "클리퍼스", "Los Angeles Lakers" to "레이커스", "Memphis Grizzlies" to "그리즐리스",
    "Miami Heat" to "히트", "Milwaukee Bucks" to "벅스", "Minnesota Timberwolves" to "울브스", "New Orleans Pelicans" to "펠리컨스",
    "New York Knicks" to "닉스", "Oklahoma City Thunder" to "선더", "Orlando Magic" to "매직", "Philadelphia 76ers" to "식서스",
    "Phoenix Suns" to "선스", "Portland Trail Blazers" to "블레이저스", "Sacramento Kings" to "킹스", "San Antonio Spurs" to "스퍼스",
    "Toronto Raptors" to "랩터스", "Utah Jazz" to "재즈", "Washington Wizards" to "위저즈",
)
