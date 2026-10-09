from docx import Document
from docx.shared import Inches, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT, WD_CELL_VERTICAL_ALIGNMENT
from docx.oxml import OxmlElement
from docx.oxml.ns import qn

OUT = r"D:\project\Virtual_Power_Plant\聚能云枢_5分钟视频录制脚本.docx"

def set_cell_shading(cell, fill):
    tc_pr = cell._tc.get_or_add_tcPr()
    shd = tc_pr.find(qn('w:shd'))
    if shd is None:
        shd = OxmlElement('w:shd')
        tc_pr.append(shd)
    shd.set(qn('w:fill'), fill)

def set_cell_border(cell, color='D9E2F3', sz='6'):
    tc_pr = cell._tc.get_or_add_tcPr()
    borders = tc_pr.first_child_found_in('w:tcBorders')
    if borders is None:
        borders = OxmlElement('w:tcBorders')
        tc_pr.append(borders)
    for edge in ('top', 'left', 'bottom', 'right', 'insideH', 'insideV'):
        tag = 'w:' + edge
        element = borders.find(qn(tag))
        if element is None:
            element = OxmlElement(tag)
            borders.append(element)
        element.set(qn('w:val'), 'single')
        element.set(qn('w:sz'), sz)
        element.set(qn('w:space'), '0')
        element.set(qn('w:color'), color)

def set_cell_margins(cell, top=100, start=120, bottom=100, end=120):
    tc_pr = cell._tc.get_or_add_tcPr()
    tc_mar = tc_pr.first_child_found_in('w:tcMar')
    if tc_mar is None:
        tc_mar = OxmlElement('w:tcMar')
        tc_pr.append(tc_mar)
    for m, v in [('top', top), ('start', start), ('bottom', bottom), ('end', end)]:
        node = tc_mar.find(qn('w:' + m))
        if node is None:
            node = OxmlElement('w:' + m)
            tc_mar.append(node)
        node.set(qn('w:w'), str(v))
        node.set(qn('w:type'), 'dxa')

def set_run_font(run, name='Microsoft YaHei', size=10.5, bold=False, color=None):
    run.font.name = name
    rpr = run._element.get_or_add_rPr()
    rpr.rFonts.set(qn('w:eastAsia'), name)
    rpr.rFonts.set(qn('w:ascii'), name)
    rpr.rFonts.set(qn('w:hAnsi'), name)
    run.font.size = Pt(size)
    run.bold = bold
    if color:
        run.font.color.rgb = RGBColor.from_string(color)

def set_cell_text(cell, text, bold=False, color='1F2937', size=9.5):
    cell.text = ''
    p = cell.paragraphs[0]
    p.paragraph_format.space_after = Pt(2)
    p.paragraph_format.line_spacing = 1.15
    for i, part in enumerate(str(text).split('\n')):
        if i:
            p.add_run().add_break()
        r = p.add_run(part)
        set_run_font(r, size=size, bold=bold, color=color)
    cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
    set_cell_margins(cell)
    set_cell_border(cell)

def add_table(doc, headers, rows, widths=None):
    table = doc.add_table(rows=1, cols=len(headers))
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.style = 'Table Grid'
    for i, h in enumerate(headers):
        set_cell_text(table.rows[0].cells[i], h, bold=True, color='FFFFFF', size=9.5)
        set_cell_shading(table.rows[0].cells[i], '1F4E79')
    for ridx, row in enumerate(rows):
        cells = table.add_row().cells
        for i, value in enumerate(row):
            set_cell_text(cells[i], value, size=9.2)
            if ridx % 2 == 1:
                set_cell_shading(cells[i], 'F4F7FB')
    if widths:
        for row in table.rows:
            for i, w in enumerate(widths):
                row.cells[i].width = Inches(w)
    doc.add_paragraph().paragraph_format.space_after = Pt(1)
    return table

def add_bullet(doc, text):
    p = doc.add_paragraph(style='List Bullet')
    p.paragraph_format.space_after = Pt(3)
    p.paragraph_format.line_spacing = 1.15
    r = p.add_run(text)
    set_run_font(r, size=10.5)

def add_segment(doc, time, title, action, speech, focus, cue):
    h = doc.add_heading(f'{time}  {title}', level=2)
    h.paragraph_format.space_before = Pt(8)
    h.paragraph_format.space_after = Pt(4)
    for label, content in [('画面怎么做', action), ('照着说', speech), ('语气提示', cue), ('这一段要突出', focus)]:
        p = doc.add_paragraph()
        p.paragraph_format.space_after = Pt(3)
        p.paragraph_format.line_spacing = 1.15
        r = p.add_run(label + '：')
        set_run_font(r, size=10.5, bold=True, color='1F4E79')
        r2 = p.add_run(content)
        set_run_font(r2, size=10.5)

doc = Document()
section = doc.sections[0]
section.top_margin = Inches(0.65)
section.bottom_margin = Inches(0.65)
section.left_margin = Inches(0.75)
section.right_margin = Inches(0.75)

styles = doc.styles
styles['Normal'].font.name = 'Microsoft YaHei'
styles['Normal']._element.rPr.rFonts.set(qn('w:eastAsia'), 'Microsoft YaHei')
styles['Normal'].font.size = Pt(10.5)
for style_name, size, color in [('Title', 22, '1F4E79'), ('Heading 1', 15, '1F4E79'), ('Heading 2', 12, '2F5597')]:
    st = styles[style_name]
    st.font.name = 'Microsoft YaHei'
    st._element.rPr.rFonts.set(qn('w:eastAsia'), 'Microsoft YaHei')
    st.font.size = Pt(size)
    st.font.bold = True
    st.font.color.rgb = RGBColor.from_string(color)

title = doc.add_paragraph(style='Title')
title.alignment = WD_ALIGN_PARAGRAPH.CENTER
title.add_run('聚能云枢 5分钟作品演示视频录制脚本')
sub = doc.add_paragraph()
sub.alignment = WD_ALIGN_PARAGRAPH.CENTER
r = sub.add_run('iCAN参赛视频执行版  ·  软件作品  ·  建议成片约4分30秒')
set_run_font(r, size=11, color='5B6573')

intro = doc.add_paragraph()
intro.paragraph_format.space_before = Pt(10)
intro.paragraph_format.space_after = Pt(8)
intro.paragraph_format.line_spacing = 1.3
r = intro.add_run('使用方法：')
set_run_font(r, size=11, bold=True, color='1F4E79')
r = intro.add_run('录制时按时间顺序操作页面；“照着说”部分可以直接朗读，也可以在熟悉后用自己的话表达。视频主线是“接收需求—智能分析—方案决策—多户协同—结果反馈”。')
set_run_font(r, size=11)

doc.add_heading('一 录制前准备', level=1)
add_table(doc, ['项目', '录制要求'], [
    ('视频格式', 'MP4；建议 1080p、30fps、H.264，成片不超过5分钟。'),
    ('文件大小', '建议控制在200MB以内；录制后检查文件大小。'),
    ('声音', '优先使用原声讲解，开启降噪并配自动字幕；背景音乐音量要低。'),
    ('画面', '浏览器只保留项目页面，关闭无关窗口、通知和弹窗；鼠标移动放慢。'),
    ('演示数据', '提前登录并准备示范数据，确认驾驶舱、服务助手、调控需求、规则建议、执行监测和预测对比页面可打开。'),
    ('AI接口', '提前测试 DeepSeek。若接口不可用，至少保证多户分摊、规则建议和模拟下发流程可以演示。'),
], widths=[1.25, 5.95])

doc.add_heading('二 本次演示的统一场景', level=1)
p = doc.add_paragraph()
p.paragraph_format.line_spacing = 1.3
r = p.add_run('建议在服务助手中输入下面这段话：\n')
set_run_font(r, size=10.5, bold=True, color='1F4E79')
r = p.add_run('“今晚18—21点，电网要求下调0.8MW；商场中央空调可以调温，地下车库充电桩可以限功率，优先保障餐饮和电梯，必要时优先使用储能。”')
set_run_font(r, size=11, bold=True)
p2 = doc.add_paragraph()
p2.paragraph_format.line_spacing = 1.25
r = p2.add_run('这段输入同时包含了时间、目标功率、可用资源和保障约束，方便完整展示智能体的理解和决策。')
set_run_font(r, size=10.5, color='5B6573')

doc.add_heading('三 5分钟分镜和逐句口播', level=1)
legend = doc.add_paragraph()
legend.paragraph_format.space_after = Pt(6)
legend.paragraph_format.line_spacing = 1.2
r = legend.add_run('口播符号说明：')
set_run_font(r, size=10.5, bold=True, color='1F4E79')
r = legend.add_run('“重音”表示提高一点音量并放慢；“/”表示停顿约0.3秒；“//”表示停顿约0.6秒；括号内是语气或动作提示。整段保持自然，不要像新闻播报。')
set_run_font(r, size=10.5)
segments = [
('0:00—0:15', '开场与作品定位', '打开登录页或系统首页，进入聚能云枢。画面保持稳定，不要一开始就快速切页面。', '大家好，/我演示的是“重音：聚能云枢”，一套面向园区和商业综合体的负荷类“重音：虚拟电厂智能仿真运营平台”。//本次以“重音：晚高峰削峰”为例，展示智能体如何“重音：接收请求、分析决策，并协同完成调控”。', '开门见山说明作品是什么，以及视频要展示智能体运行过程。', '语速中等；“聚能云枢”“虚拟电厂智能仿真运营平台”“接收请求、分析决策”要放慢并加重。'),
('0:15—0:35', '运营驾驶舱总览', '进入“运营驾驶舱”，停留在指标卡、负荷趋势和资源分布等核心区域。', '登录后首先进入“重音：运营驾驶舱”，/可以查看聚合资源、负荷趋势和运行状态等关键指标，/快速了解当前运营情况。', '体现平台不是单一AI页面，而是统一运营平台。', '语气像带评委看全局；“关键指标”后停顿一下。'),
('0:35—0:55', '资源和负荷基础', '依次打开“资源管理”“负荷分析”“可调能力”页面；每页停留几秒，展示列表或曲线。', '资源管理记录商场、写字楼、储能和充电桩等户号。/负荷分析提供一天“重音：96个时间点”的负荷曲线。/可调能力申报记录各户在指定时段的最大和最小功率，/这些数据会参与后续的“重音：计划分摊”。', '说明AI后面的数据基础：资源台账、负荷曲线和可调能力申报。', '三页切换时不要抢话；每句结尾降调，最后“计划分摊”加重。'),
('0:55—1:35', '智能体接收用户请求', '进入“智能调控—服务助手”，切换到“生成调控方案”，粘贴统一场景，点击“生成方案草稿”。等待结果时不要频繁移动鼠标。', '现在模拟接收到一条“重音：电网削峰请求”。/我在服务助手中输入需求、时间窗口、目标功率、可用资源和需要优先保障的对象。//智能体首先“重音：理解自然语言请求”，/再生成“重音：结构化的调控方案草稿”。', '这是视频最关键的AI输入过程，要让评委看清输入内容和返回结果。', '“现在模拟”语速稍慢；点击生成后停顿1秒，再说“智能体首先理解”。'),
('1:35—1:55', '人工确认方案', '展示方案名称、分摊模式、方案说明三个字段；如有需要修改一个字段，然后点击“确认入库方案库”。', '系统返回方案名称、分摊模式和方案说明。/工作人员可以修改草稿，确认无误后再入库。//这里体现的是“重音：人工确认机制”，/智能体负责辅助决策，/不直接绕过权限控制设备。', '体现AI可编辑、可审查，避免给人“AI自动控制设备”的误解。', '“人工确认机制”要明显加重；“不直接”前停顿，语气坚定。'),
('1:55—2:35', '接入需求并多户编制', '进入“调控管理—电网调控需求”，新建或选择需求，填写18点到21点、下调0.8MW，绑定刚才的方案，点击“按方案编制”。', '接下来进入电网调控需求页面，/录入“重音：18点到21点、下调0.8MW”的需求，/并绑定刚才生成的方案。//点击“重音：按方案编制”后，/系统优先读取各户已经申报的可调能力，/按照分摊策略把一条需求拆成“重音：多个户号计划”。', '清楚展示“用户请求如何进入业务系统并触发决策”。', '数字读慢；点击按方案编制后停顿，让评委看见加载和结果。'),
('2:35—2:55', '展示多户协同结果', '展开编制结果，展示多个户号、目标下调量和分摊依据；尽量让备注字段完整可见。', '这里可以看到，/不再是单个户号承担全部压力，/而是生成“重音：多户协同计划”。/每条计划都显示目标下调量和分摊依据，/结果可以追溯、可以复核。', '这是项目区别于单户调控的核心亮点。', '先慢后快；“不再是”稍停，“多户协同计划”用全段最强重音。'),
('2:55—3:15', '规则建议与安全边界', '进入“智能调控—调控规则建议”，选择当前需求，点击“生成规则建议”，展示空调、储能、充电等建议和缺口提示。', '在规则建议模块中，系统根据资源类型给出可执行参数。/例如空调调高设定温度、储能放电量、充电桩限功率，/并提示是否存在能力缺口。//“重音：规则引擎”保证建议具有确定性和可解释性。', '强调大模型负责理解和生成，规则引擎负责量化和校验。', '举例时用平稳语气；“确定性和可解释性”放慢并收尾。'),
('3:15—3:35', '模拟下发与执行监测', '回到需求或计划页面，点击“模拟下发”，再进入“执行监测”，展示状态、进度或成功率。', '确认计划后进行“重音：模拟下发”，/并进入执行监测页面查看计划状态、执行进度和响应效果。//这样就完成了从“接收需求、方案生成”到“重音：计划执行”的闭环。', '把“分析决策”落到“反馈结果”，形成完整运行过程。', '点击模拟下发前停顿半秒；“闭环”说完停顿，让画面停住。'),
('3:35—3:55', '收益与碳排结果', '打开“收益测算”和“碳排中和”，各停留约8秒，展示激励、考核、减排或中和结果。', '调控完成后，/可以在收益测算模块查看激励、考核和净收益，/在碳排中和模块查看减排和绿色效益，/体现平台的“重音：实际运营价值”。', '回答“这个作品实际有什么用”，不要只展示技术。', '这是价值总结段，语气比前面更有肯定感，但不要夸张。'),
('3:55—4:20', '电价预测与AI复盘', '进入“气象电价—预测对比”，选择有数据的交易日和城市，点击“拉取并对比”或“AI复盘”，展示预测曲线、实际曲线和复盘文字。', '平台还支持“重音：电价预测复盘”。/选择交易日和城市后，可以对比96点预测曲线与实际曲线，/再点击AI复盘，/系统输出主要误差时段、可能原因和调优建议。', '补充展示第二条智能闭环：预测、对比、复盘。', '“电价预测复盘”要作为新亮点抬高语气；点击AI复盘后留出等待时间。'),
('4:20—4:35', '知识沉淀与结尾', '展示追问区或知识库写入结果，随后回到驾驶舱或停在复盘结果页面。', '工作人员可以继续追问误差原因，/确认结论后写入知识库。//最终形成“重音：资源管理、智能调控、执行监测、收益分析和知识沉淀”的完整闭环。/谢谢观看。', '用一句话总结业务价值，4分35秒左右结束，留出剪辑余量。', '最后一句放慢；“完整闭环”是收束重音，“谢谢观看”自然、简短。'),
]
for seg in segments:
    add_segment(doc, *seg)

doc.add_heading('四 录制时的关键注意事项', level=1)
for item in [
    '不要把所有菜单都快速点一遍；优先保证“输入请求—AI返回—人工确认—多户计划—执行反馈”连续可见。',
    'AI返回结果后停留3—5秒，让评委有时间看清方案名称、分摊模式和说明。',
    '展示多户计划时，尽量让户号、目标下调量和分摊依据同时出现在画面中。',
    '口播不要说“真实控制了设备”或“已经接入真实电网”；当前作品定位是仿真运营和教学实训原型。',
    '如果AI接口临时失败，保留“规则建议、多户分摊、模拟下发、监测”主线，并在字幕中写“AI接口异常时可回退本地知识库与规则能力”。',
    '每个页面切换后先停顿半秒再说话，方便后期剪辑和字幕识别。',
]:
    add_bullet(doc, item)

doc.add_heading('五 导出前检查清单', level=1)
add_table(doc, ['检查项', '完成'], [
    ('视频格式为 MP4', '□'),
    ('视频时长不超过5分钟', '□'),
    ('文件大小不超过200MB', '□'),
    ('声音清楚，原声与字幕同步', '□'),
    ('清楚展示用户请求和AI返回', '□'),
    ('清楚展示人工确认和规则建议', '□'),
    ('清楚展示一条需求拆成多户计划', '□'),
    ('清楚展示模拟下发和执行监测', '□'),
    ('展示收益或碳排实际应用价值', '□'),
    ('展示电价预测对比或AI复盘', '□'),
    ('没有账号密码、密钥和个人隐私泄露', '□'),
], widths=[5.8, 1.4])

doc.add_heading('六 声音选择结论', level=1)
p = doc.add_paragraph()
p.paragraph_format.line_spacing = 1.3
r = p.add_run('推荐：原声讲解 + 自动字幕 + 轻微降噪。')
set_run_font(r, size=11, bold=True, color='1F4E79')
r = p.add_run(' 原声更能证明你理解项目，也更符合iCAN作品展示和答辩场景。AI配音可以作为备用方案，但不建议全程使用，因为语气容易平、情绪不自然，评委也不容易感受到你的参与。')
set_run_font(r, size=10.5)

doc.add_paragraph()
source = doc.add_paragraph()
source.paragraph_format.space_before = Pt(8)
r = source.add_run('脚本依据：')
set_run_font(r, size=9, bold=True, color='5B6573')
r = source.add_run('项目《聚能云枢》产品说明书中的功能说明与用户操作流程，结合当前前端页面实际入口整理。')
set_run_font(r, size=9, color='5B6573')

footer = section.footer.paragraphs[0]
footer.alignment = WD_ALIGN_PARAGRAPH.CENTER
r = footer.add_run('聚能云枢 · iCAN作品演示视频录制脚本')
set_run_font(r, size=8.5, color='7F8C8D')

doc.save(OUT)
print(OUT)

