"""Build deterministic, authored fixtures and original cover illustrations."""
import json
import sqlite3
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / '.local/sample-data'

GROUPS = [
 ('travel', 'Đi đây, đi đó', 'Du lịch', 'Chuẩn bị cho chuyến đi: hỏi đường, đặt phòng và di chuyển.', '''journey|hành trình;reservation|sự đặt chỗ;available|có sẵn;station|nhà ga;ticket|vé;arrival|sự đến nơi;depart|khởi hành;return|trở về;luggage|hành lý;platform|sân ga;book|đặt trước;request|yêu cầu;passport|hộ chiếu;airport|sân bay;flight|chuyến bay;delay|sự chậm trễ;destination|điểm đến;hotel|khách sạn;receipt|biên lai;explore|khám phá'''),
 ('everyday', 'Một ngày bình thường', 'Đời sống', 'Những từ nhỏ xuất hiện trong cuộc sống mỗi ngày.', '''morning|buổi sáng;breakfast|bữa sáng;kitchen|nhà bếp;window|cửa sổ;neighbour|người hàng xóm;quiet|yên tĩnh;busy|bận rộn;routine|thói quen hàng ngày;clean|sạch sẽ;tidy|gọn gàng;comfortable|thoải mái;prepare|chuẩn bị;carry|mang theo;borrow|mượn;lend|cho mượn;repair|sửa chữa;weather|thời tiết;umbrella|cái ô;appointment|cuộc hẹn;errand|việc vặt'''),
 ('work', 'Chuyện ở công ty', 'Công việc', 'Trao đổi với đồng nghiệp và trình bày ý tưởng rõ ràng.', '''meeting|cuộc họp;deadline|hạn chót;colleague|đồng nghiệp;project|dự án;feedback|ý kiến phản hồi;proposal|đề xuất;budget|ngân sách;schedule|lịch trình;task|nhiệm vụ;priority|sự ưu tiên;negotiate|đàm phán;collaborate|hợp tác;achieve|đạt được;improve|cải thiện;efficient|hiệu quả;responsibility|trách nhiệm;promotion|sự thăng chức;interview|buổi phỏng vấn;experience|kinh nghiệm;opportunity|cơ hội'''),
 ('study', 'Học điều mới', 'Học tập', 'Đọc, đặt câu hỏi và xây dựng thói quen học tập.', '''lesson|bài học;chapter|chương sách;notebook|quyển vở;library|thư viện;research|nghiên cứu;knowledge|kiến thức;curious|tò mò;understand|hiểu;explain|giải thích;practise|luyện tập;revise|ôn lại;memorise|ghi nhớ;concentrate|tập trung;question|câu hỏi;answer|câu trả lời;mistake|lỗi sai;progress|sự tiến bộ;challenge|thử thách;solution|giải pháp;discovery|sự khám phá'''),
 ('feelings', 'Gọi tên cảm xúc', 'Cảm xúc', 'Diễn đạt cảm xúc, suy nghĩ và những chuyển biến bên trong.', '''happy|vui vẻ;sad|buồn;excited|hào hứng;anxious|lo lắng;calm|bình tĩnh;grateful|biết ơn;proud|tự hào;lonely|cô đơn;hopeful|đầy hy vọng;frustrated|bực bội;relieved|nhẹ nhõm;confident|tự tin;hesitate|do dự;resilient|kiên cường;steady|vững vàng;notice|nhận thấy;serendipity|sự tình cờ may mắn;unwind|thư giãn;empathy|sự đồng cảm;contentment|sự mãn nguyện'''),
 ('technology', 'Thế giới số', 'Công nghệ', 'Hiểu những cuộc trò chuyện về phần mềm và thiết bị.', '''computer|máy tính;keyboard|bàn phím;screen|màn hình;network|mạng;password|mật khẩu;privacy|sự riêng tư;update|bản cập nhật;download|tải xuống;upload|tải lên;storage|không gian lưu trữ;device|thiết bị;battery|pin;wireless|không dây;software|phần mềm;hardware|phần cứng;database|cơ sở dữ liệu;algorithm|thuật toán;notification|thông báo;backup|bản sao lưu;connection|kết nối'''),
 ('food', 'Ăn ngon, nói chuyện vui', 'Ẩm thực', 'Gọi món và chia sẻ những hương vị bạn thích.', '''restaurant|nhà hàng;menu|thực đơn;order|gọi món;flavour|hương vị;ingredient|nguyên liệu;recipe|công thức nấu ăn;delicious|ngon;spicy|cay;sweet|ngọt;sour|chua;bitter|đắng;fresh|tươi;portion|khẩu phần;vegetarian|người ăn chay;allergy|dị ứng;recommend|giới thiệu;dessert|món tráng miệng;beverage|đồ uống;takeaway|đồ ăn mang đi;bill|hóa đơn'''),
 ('nature', 'Ra ngoài một chút', 'Thiên nhiên', 'Nhìn gần hơn vào thiên nhiên và những chuyến dạo bộ.', '''forest|rừng;river|sông;mountain|núi;valley|thung lũng;ocean|đại dương;coast|bờ biển;sunrise|bình minh;sunset|hoàng hôn;breeze|gió nhẹ;shadow|bóng râm;leaf|lá cây;branch|cành cây;root|rễ cây;blossom|hoa;wildlife|động vật hoang dã;habitat|môi trường sống;conservation|sự bảo tồn;wander|đi lang thang;stroll|đi dạo;meander|đi quanh co'''),
 ('conversation', 'Những cuộc trò chuyện giúp bạn kết nối với mọi người', 'Giao tiếp', 'Từ chào hỏi ban đầu đến trao đổi quan điểm, đồng tình và bất đồng một cách lịch sự. Bộ từ có mô tả dài để kiểm tra cách hiển thị trên màn hình nhỏ.', '''greeting|lời chào;introduce|giới thiệu;conversation|cuộc trò chuyện;opinion|ý kiến;agree|đồng ý;disagree|không đồng ý;suggest|đề nghị;invite|mời;apologise|xin lỗi;appreciate|trân trọng;clarify|làm rõ;interrupt|ngắt lời;listen|lắng nghe;respond|phản hồi;polite|lịch sự;honest|trung thực;patient|kiên nhẫn;support|ủng hộ;encourage|khuyến khích;trust|tin tưởng'''),
 ('small-steps', 'Từng bước nhỏ', 'Thói quen', 'Một bộ từ ngắn để hoàn thành trong vài phút.', '''begin|bắt đầu;continue|tiếp tục;finish|kết thúc;repeat|lặp lại;reflect|suy ngẫm'''),
]

def generate():
    OUT.mkdir(parents=True, exist_ok=True)
    words, decks = [], []
    for group_index, (key, name, topic, description, pairs) in enumerate(GROUPS):
        ids = []
        for index, pair in enumerate(pairs.split(';')):
            spelling, meaning = pair.split('|')
            wid = 'sample-' + spelling
            ids.append(wid)
            words.append(dict(wordId=wid, version=1, spelling=spelling, otherSpellings=[], meanings=[dict(id=wid+'-m1', partOfSpeech='verb' if spelling in {'begin','continue','finish','repeat','reflect','wander','stroll','meander','notice','hesitate','unwind','depart','return','book','request','explore','borrow','lend','repair','prepare','carry','negotiate','collaborate','achieve','improve','understand','explain','practise','revise','memorise','concentrate','recommend','introduce','agree','disagree','suggest','invite','apologise','appreciate','clarify','interrupt','listen','respond','support','encourage','trust'} else 'noun', text=meaning)], dictionaryRefs=[dict(sourceId='fallen-sample-authored', sourceEntryId='av:'+spelling, sourceVersion='1')], active=True, listenAllowed=True))
        decks.append(dict(id='sample-'+key, name=name, topic=topic, description=description, wordIds=ids))
        cover(OUT / (key+'.svg'), group_index)
    # Original lexical cases deliberately cover optional fields without fabricated IPA.
    by_word = {w['spelling']:w for w in words}
    for spelling in 'available quiet busy clean tidy comfortable efficient curious happy sad excited anxious calm grateful proud lonely hopeful frustrated relieved confident resilient steady wireless delicious spicy sweet sour bitter fresh vegetarian polite honest patient'.split():
        by_word[spelling]['meanings'][0]['partOfSpeech']='adjective'
    for spelling in 'research download upload order'.split():
        by_word[spelling]['meanings'][0]['partOfSpeech']='verb'
    examples = {
      'journey': ('Our journey begins tomorrow.', 'Hành trình của chúng tôi bắt đầu vào ngày mai.'),
      'arrival': ('Please confirm your arrival time.', 'Vui lòng xác nhận giờ đến của bạn.'),
      'serendipity': ('Finding this book was pure serendipity.', 'Tìm thấy cuốn sách này hoàn toàn là một sự tình cờ may mắn.'),
      'hesitate': ('Do not hesitate to ask for help.', 'Đừng ngần ngại nhờ giúp đỡ.'),
      'unwind': ('I read to unwind after work.', 'Tôi đọc sách để thư giãn sau giờ làm.'),
      'wander': ('We wandered through the old town.', 'Chúng tôi lang thang qua khu phố cổ.'),
      'meeting': ('The meeting starts at nine.', 'Cuộc họp bắt đầu lúc chín giờ.'),
      'learn': ('We learn something new every day.', 'Chúng ta học điều mới mỗi ngày.'),
    }
    for spelling, (example, translation) in examples.items():
        if spelling in by_word: by_word[spelling]['meanings'][0].update(example=example, exampleTranslation=translation)
    extras = {'book':[('noun','quyển sách')], 'return':[('noun','sự trở về'),('verb','trả lại')], 'platform':[('noun','nền tảng công nghệ')], 'branch':[('noun','chi nhánh')], 'root':[('noun','nguồn gốc')], 'order':[('noun','thứ tự'),('noun','đơn hàng')], 'screen':[('verb','sàng lọc')], 'reflect':[('verb','phản chiếu')], 'arrival':[('noun','người hoặc vật mới đến')]}
    for spelling, senses in extras.items():
        word=by_word[spelling]
        word['meanings'] += [dict(id=word['wordId']+f'-m{i+2}',partOfSpeech=part,text=text) for i,(part,text) in enumerate(senses)]
    for spelling, aliases in {'journey':['journeys'],'book':['books','booked'],'begin':['began','begun'],'wander':['wandered','wandering'],'practise':['practice'],'apologise':['apologize'],'neighbour':['neighbor'],'memorise':['memorize']}.items(): by_word[spelling]['otherSpellings']=aliases
    for spelling, ipa in {'journey':'/ˈdʒɜːni/','book':'/bʊk/','arrival':'/əˈraɪvəl/','hesitate':'/ˈhezɪteɪt/','wander':'/ˈwɒndə/','serendipity':'/ˌserənˈdɪpəti/','unwind':'/ʌnˈwaɪnd/'}.items(): by_word[spelling]['phonetic']=ipa
    # Extend to 200 distinct words, including layout and listening cases.
    for spelling, meaning, part in [('take care of','chăm sóc','phrase'),("don't",'dạng rút gọn của do not','contraction'),('well-being','trạng thái khỏe mạnh và hạnh phúc','noun'),('responsible','có trách nhiệm','adjective'),('unpredictability','tính khó đoán','noun'),('roam','đi lang thang','verb'),('wanderer','người đi lang thang','noun'),('brief','ngắn gọn','adjective'),('concise','súc tích','adjective'),('complete','hoàn chỉnh','adjective'),('unfinished','chưa hoàn thành','adjective'),('empty','trống','adjective'),('full','đầy','adjective'),('learn','học','verb'),('learning','việc học','noun')]:
        wid='sample-'+spelling.replace(' ','-').replace("'",'')
        words.append(dict(wordId=wid,version=1,spelling=spelling,otherSpellings=[],meanings=[dict(id=wid+'-m1',partOfSpeech=part,text=meaning)],dictionaryRefs=[dict(sourceId='fallen-sample-authored',sourceEntryId='av:'+spelling,sourceVersion='1')],active=True,listenAllowed=spelling!="don't"))
    def connection(a,b,kind):
        return dict(sourceWordId='sample-'+a,sourceWordVersion=1,sourceMeaningId='sample-'+a+'-m1',targetWordId='sample-'+b,targetWordVersion=1,targetMeaningId='sample-'+b+'-m1',type=kind,dictionaryRefs=words[0]['dictionaryRefs'])
    manifest=dict(releaseId='fallen-sample-v1', sources=[dict(sourceId='fallen-sample-authored',name='fallEN original sample content',version='1',license='Original text and illustrations authored for this local sample suite.',redistributionAllowed=True)],words=words,connections=[connection('wander','roam','SYNONYM'),connection('wander','stroll','SYNONYM'),connection('wander','wanderer','WORD_FAMILY'),connection('brief','concise','SYNONYM'),connection('complete','unfinished','ANTONYM'),connection('empty','full','ANTONYM'),connection('learn','learning','WORD_FAMILY')])
    database = ROOT / '.local/kala-full/kala-structured-v2.sqlite'
    if database.exists():
        with sqlite3.connect(f'file:{database.as_posix()}?mode=ro', uri=True) as lexical:
            for word in words:
                row = lexical.execute('SELECT e.phonetic FROM lookup k JOIN entry e ON e.direction=k.direction AND e.id=k.entry_id WHERE k.direction=? AND k.lookup=? LIMIT 1', ('av',word['spelling'].lower())).fetchone()
                if row and row[0]: word['phonetic']=row[0]
    fallback = {'take care of':'/teɪk keər əv/', "don't":'/dəʊnt/', 'well-being':'/ˌwel ˈbiːɪŋ/', 'memorise':'/ˈmeməraɪz/'}
    for word in words:
        if not word.get('phonetic') and word['spelling'] in fallback: word['phonetic']=fallback[word['spelling']]
    missing=[word['spelling'] for word in words if not word.get('phonetic')]
    assert not missing, f'Missing pronunciations: {missing}'
    assert len(words)==200 and len({w['wordId'] for w in words})==200
    (OUT/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2),encoding='utf-8')
    (OUT/'decks.json').write_text(json.dumps(decks,ensure_ascii=False,indent=2),encoding='utf-8')
    print(f'Generated {len(words)} words, {len(decks)} decks and original covers in {OUT}')

def cover(path, index):
    palettes=[('#173F42','#C4DEC0'),('#77563C','#F3DDB5'),('#28485C','#D3DFE5'),('#60513B','#E8D39E'),('#654F68','#E9C8CF'),('#253E58','#9BCFC8'),('#934C36','#F6D6A4'),('#244B3A','#BED39F'),('#764C37','#E8C8AF'),('#3C5150','#CDE1C1')]
    bg, ink=palettes[index]
    motifs = [
        '<rect x="110" y="140" width="340" height="180" rx="26"/><g fill="BG"><rect x="150" y="178" width="65" height="65" rx="9"/><rect x="245" y="178" width="65" height="65" rx="9"/><rect x="340" y="178" width="65" height="65" rx="9"/><circle cx="175" cy="320" r="25"/><circle cx="385" cy="320" r="25"/></g>',
        '<path d="M120 230L290 90 460 230V370H120Z"/><rect x="235" y="250" width="105" height="120" rx="8" fill="BG"/>',
        '<rect x="100" y="150" width="370" height="210" rx="20"/><rect x="230" y="110" width="110" height="50" rx="10" fill="none" stroke="INK" stroke-width="14"/><path d="M110 240H460" stroke="BG" stroke-width="10"/>',
        '<rect x="100" y="145" width="90" height="230" rx="12"/><rect x="215" y="110" width="90" height="265" rx="12"/><rect x="330" y="170" width="90" height="205" rx="12"/>',
        '<path d="M290 340C40 200 185 60 290 170 395 60 540 200 290 340Z"/>',
        '<rect x="100" y="120" width="370" height="220" rx="20"/><rect x="120" y="140" width="330" height="170" rx="10" fill="BG"/><path d="M175 260L240 190 310 230 395 170" fill="none" stroke="INK" stroke-width="12"/><path d="M285 340V375H185 385" fill="none" stroke="INK" stroke-width="14"/>',
        '<circle cx="290" cy="250" r="150"/><circle cx="290" cy="250" r="115" fill="none" stroke="BG" stroke-width="8"/><circle cx="290" cy="250" r="55" fill="BG"/>',
        '<path d="M280 375V150" stroke="INK" stroke-width="14"/><ellipse cx="235" cy="175" rx="60" ry="30"/><ellipse cx="330" cy="230" rx="60" ry="30"/><ellipse cx="230" cy="290" rx="60" ry="30"/>',
        '<rect x="90" y="120" width="350" height="200" rx="45"/><path d="M170 300V370L250 300Z"/><circle cx="185" cy="220" r="14" fill="BG"/><circle cx="265" cy="220" r="14" fill="BG"/><circle cx="345" cy="220" r="14" fill="BG"/>',
        '<path d="M100 360H200V280H300V200H400V120H490" fill="none" stroke="INK" stroke-width="26"/>',
    ]
    shape=motifs[index].replace('BG',bg).replace('INK',ink)
    path.write_text(f'<svg xmlns="http://www.w3.org/2000/svg" width="600" height="450"><rect width="600" height="450" fill="{bg}"/><circle cx="530" cy="10" r="180" fill="{ink}" opacity=".16"/><g fill="{ink}">{shape}</g></svg>',encoding='utf-8')
if __name__=='__main__': generate()
