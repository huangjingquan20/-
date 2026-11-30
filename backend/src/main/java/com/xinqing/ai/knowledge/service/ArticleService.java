package com.xinqing.ai.knowledge.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.xinqing.ai.cache.RedisKeys;
import com.xinqing.ai.cache.RedisSupport;
import com.xinqing.ai.knowledge.mapper.ArticleMapper;
import com.xinqing.ai.knowledge.mapper.CategoryMapper;
import com.xinqing.ai.knowledge.model.KnowledgeArticle;
import com.xinqing.ai.security.SqlLikeEscape;
import java.time.Duration;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ArticleService {

  private static final Logger log = LoggerFactory.getLogger(ArticleService.class);
  private static final Duration ARTICLE_CACHE_TTL = Duration.ofMinutes(10);
  private static final TypeReference<List<KnowledgeArticle>> ARTICLE_LIST_TYPE =
    new TypeReference<>() {};

  private final ArticleMapper articleMapper;
  private final CategoryMapper categoryMapper;
  private final RedisSupport redisSupport;

  /**
   * 心理咨询常见核心意图与领域的正则表达式及关联关键词库。
   * 用户提问无论是口语化（如「睡不着」「心慌」「不想上班」「没力气」）
   * 还是描述性表达，均能通过正则快速捕获意图并关联相关主题标签。
   */
  private static final List<IntentPattern> INTENT_PATTERNS = List.of(
    // 1. 睡眠与失眠领域
    new IntentPattern(
      Pattern.compile("(?i)(失眠|睡不着|睡眠|入睡困难|浅睡|易醒|梦多|多梦|早醒|熬夜|黑眼圈|夜醒|整宿|闭不上眼|睡眠质量|惊醒|无法入睡)"),
      Set.of("失眠", "睡眠健康", "心理调适", "放松技巧", "放松练习", "正念冥想")
    ),
    // 2. 职场、工作压力与职业倦怠领域
    new IntentPattern(
      Pattern.compile("(?i)(工作|职场|加班|压力|累|疲倦|倦怠|内耗|不想上班|力不从心|辞职|透支|压得慌|喘不过气|工位|领导|老板|业绩|打工人|KPI|工作量|压抑)"),
      Set.of("职业倦怠", "工作压力", "职场心理", "压力缓解", "拖延", "情绪管理")
    ),
    // 3. 情绪低落、抑郁、难过与情绪管理
    new IntentPattern(
      Pattern.compile("(?i)(抑郁|难过|伤心|想哭|哭泣|崩溃|绝望|痛苦|委屈|烦躁|消沉|低落|心烦|心累|负能量|情绪失控|压抑|情绪不稳定|难受)"),
      Set.of("情绪管理", "情绪调节", "自我觉察", "心理健康", "心理调适", "自我关怀")
    ),
    // 4. 焦虑、紧张、心慌与惊恐
    new IntentPattern(
      Pattern.compile("(?i)(焦虑|心慌|坐立难安|紧绷|担忧|害怕|恐惧|恐慌|发慌|胡思乱想|神经衰弱|手心出汗|心跳加速|不知所措)"),
      Set.of("社交焦虑", "情绪调节", "放松技巧", "呼吸练习", "自我关爱")
    ),
    // 5. 呼吸练习、正念、冥想与放松舒缓
    new IntentPattern(
      Pattern.compile("(?i)(呼吸|深呼吸|放松|静下心|平静|正念|冥想|紧绷|打坐|舒缓|缓和|安抚|心乱|平复情绪)"),
      Set.of("呼吸练习", "放松技巧", "正念冥想", "放松练习", "情绪调节")
    ),
    // 6. 社交障碍、人际关系与心理边界
    new IntentPattern(
      Pattern.compile("(?i)(社交|人际|社恐|害怕见人|交流|朋友|同事|恋爱|失恋|孤独|没人理|被孤立|讨好|心理边界|拒绝|边界感|冷战|吵架|不合群|融不进|相处)"),
      Set.of("社交焦虑", "人际关系", "心理边界", "共情疲劳", "自信心", "自我关爱")
    ),
    // 7. 拖延症、自律障碍与动力缺乏
    new IntentPattern(
      Pattern.compile("(?i)(拖延|不想动|没动力|缺乏动力|注意力不集中|走神|自律|懒|拖拉|推迟|不想做|没心思|提不起劲|沉迷手机)"),
      Set.of("拖延", "自我管理", "情绪调节", "压力缓解")
    ),
    // 8. 自我怀疑、自责、自卑与自我关怀
    new IntentPattern(
      Pattern.compile("(?i)(自卑|自我否定|讨厌自己|否定自己|自责|内疚|怀疑自己|觉得自己差|对自己不满意|放不过自己|自我关怀|接纳自己|爱自己|自我厌恶|自我批评)"),
      Set.of("自我关怀", "自我接纳", "心理健康", "自我关爱")
    ),
    // 9. 共情疲劳、情感耗竭
    new IntentPattern(
      Pattern.compile("(?i)(共情|倾听|听别人抱怨|负能量|替别人难受|负担|同情|心理疲惫|为别人操心)"),
      Set.of("共情疲劳", "人际关系", "自我关爱", "心理边界")
    )
  );

  private record IntentPattern(Pattern pattern, Set<String> targetKeywords) {}

  // 正则提取 2~6 字中文词汇
  private static final Pattern CHINESE_WORD_PATTERN = Pattern.compile("[\\u4e00-\\u9fa5]{2,6}");

  // 常见中文口语化停用词，过滤以聚焦高价值特征词
  private static final Set<String> STOP_WORDS = Set.of(
    "我们", "你们", "他们", "什么", "怎么", "可以", "这个", "那个", "为什么", "一下",
    "有点", "很多", "非常", "总是", "最近", "感到", "觉得", "好像", "这样", "那样",
    "现在", "今天", "明天", "之后", "之前", "因为", "所以", "如果", "还是", "但是",
    "就是", "而且", "然后", "一个", "没有", "不是", "有没有", "怎么办", "如何", "怎样",
    "自己", "别人", "感觉", "真的", "一直"
  );

  public ArticleService(ArticleMapper articleMapper, CategoryMapper categoryMapper) {
    this(articleMapper, categoryMapper, null);
  }

  @Autowired
  public ArticleService(
    ArticleMapper articleMapper,
    CategoryMapper categoryMapper,
    RedisSupport redisSupport
  ) {
    this.articleMapper = articleMapper;
    this.categoryMapper = categoryMapper;
    this.redisSupport = redisSupport;
  }

  /** 分类必须来自 knowledge_category 表，避免写进拼错的自定义分类。 */
  public boolean categoryExists(String name) {
    return name != null && !name.isBlank() && categoryMapper.countByName(name.trim()) > 0;
  }

  public List<KnowledgeArticle> findPublished() {
    if (redisSupport != null) {
      Optional<List<KnowledgeArticle>> cached = redisSupport.getJson(
        RedisKeys.KB_PUBLISHED_ARTICLES,
        ARTICLE_LIST_TYPE
      );
      if (cached.isPresent()) {
        return cached.get();
      }
    }
    List<KnowledgeArticle> articles = articleMapper.findPublished();
    if (redisSupport != null && articles != null) {
      redisSupport.setJson(RedisKeys.KB_PUBLISHED_ARTICLES, articles, ARTICLE_CACHE_TTL);
    }
    return articles;
  }

  public List<KnowledgeArticle> findAll(String keyword, String category, String status) {
    return articleMapper.findAll(SqlLikeEscape.escape(keyword), category, status);
  }

  public KnowledgeArticle findById(Long id) {
    return articleMapper.findById(id);
  }

  public KnowledgeArticle findPublishedById(Long id) {
    if (id == null) {
      return null;
    }
    if (redisSupport != null) {
      Optional<KnowledgeArticle> cached = redisSupport.getJson(
        RedisKeys.kbArticle(id),
        KnowledgeArticle.class
      );
      if (cached.isPresent()) {
        return cached.get();
      }
    }
    KnowledgeArticle article = articleMapper.findPublishedById(id);
    if (redisSupport != null && article != null) {
      redisSupport.setJson(RedisKeys.kbArticle(id), article, ARTICLE_CACHE_TTL);
    }
    return article;
  }

  public KnowledgeArticle create(KnowledgeArticle article) {
    if (article.getAuthor() == null || article.getAuthor().isBlank()) {
      article.setAuthor("系统管理员");
    }
    if (article.getStatus() == null || article.getStatus().isBlank()) {
      article.setStatus("已发布");
    }
    articleMapper.insert(article);
    evictArticleCaches(article.getId(), true);
    return article;
  }

  public KnowledgeArticle update(Long id, KnowledgeArticle article) {
    KnowledgeArticle existing = articleMapper.findById(id);
    if (existing == null) {
      return null;
    }
    article.setId(id);
    articleMapper.update(article);
    evictArticleCaches(id, true);
    return articleMapper.findById(id);
  }

  public boolean delete(Long id) {
    boolean deleted = articleMapper.deleteById(id) > 0;
    if (deleted) {
      evictArticleCaches(id, true);
    }
    return deleted;
  }

  public void incrementViews(Long id) {
    articleMapper.incrementViews(id);
    evictArticleCaches(id, false);
  }

  private void evictArticleCaches(Long id, boolean evictOverview) {
    if (redisSupport == null) {
      return;
    }
    List<String> keys = new ArrayList<>();
    keys.add(RedisKeys.KB_PUBLISHED_ARTICLES);
    if (id != null) {
      keys.add(RedisKeys.kbArticle(id));
    }
    if (evictOverview) {
      keys.add(RedisKeys.ADMIN_OVERVIEW);
    }
    redisSupport.delete(keys.toArray(String[]::new));
  }

  /**
   * 基于智能正则表达式匹配与语义特征打分，根据用户提问内容在知识库中检索最相关的文章。
   *
   * @param userMessage 用户在咨询对话框中输入的语句
   * @param limit 期望返回的最大文章数量（如 3 篇）
   * @return 匹配度最高的知识库文章列表
   */
  public List<KnowledgeArticle> matchByMessage(String userMessage, int limit) {
    if (userMessage == null || userMessage.isBlank()) {
      return List.of();
    }
    String cleanMessage = userMessage.trim();
    if (cleanMessage.isBlank()) {
      return List.of();
    }

    // 1. 获取所有已发布的知识库文章（走 Redis 缓存，减少 AI 对话每次检索时的全表查询）
    List<KnowledgeArticle> publishedArticles = findPublished();
    if (publishedArticles == null || publishedArticles.isEmpty()) {
      return List.of();
    }

    // 2. 匹配意图正则库，捕获意图涉及的目标关键词
    Set<String> matchedIntentsKeywords = new HashSet<>();
    for (IntentPattern ip : INTENT_PATTERNS) {
      if (ip.pattern().matcher(cleanMessage).find()) {
        matchedIntentsKeywords.addAll(ip.targetKeywords());
      }
    }

    // 3. 从用户提问中提取中文词汇（正则切词）
    Set<String> extractedWords = extractChineseWords(cleanMessage);

    // 4. 对所有已发布文章计算正则匹配得分
    Map<KnowledgeArticle, Integer> articleScores = new HashMap<>();
    for (KnowledgeArticle article : publishedArticles) {
      int score = calculateMatchScore(article, cleanMessage, extractedWords, matchedIntentsKeywords);
      if (score > 0) {
        articleScores.put(article, score);
      }
    }

    // 5. 柔性兜底：若得分为 0 但提问带有一般性情绪或求助意向，推荐基础心理调适文章
    if (articleScores.isEmpty() && isGeneralEmotionalQuery(cleanMessage)) {
      for (KnowledgeArticle article : publishedArticles) {
        if (article.getCategory() != null && 
            (article.getCategory().contains("基础") || article.getCategory().contains("情绪"))) {
          articleScores.put(article, 10 + article.getViews() / 10);
        }
      }
    }

    // 6. 按得分降序排序（同分时按浏览量优先），取前 limit 项
    List<KnowledgeArticle> result = articleScores.entrySet().stream()
      .sorted((e1, e2) -> {
        int cmp = Integer.compare(e2.getValue(), e1.getValue());
        if (cmp != 0) return cmp;
        return Integer.compare(e2.getKey().getViews(), e1.getKey().getViews());
      })
      .limit(limit)
      .map(Map.Entry::getKey)
      .toList();

    log.debug("知识库正则匹配成功: 提问='{}', 命中文章数={}", cleanMessage, result.size());
    return result;
  }

  /**
   * 综合加权计分逻辑：
   * - 意图正则库命中（+18分）
   * - 标签正则直接匹配（+20分）
   * - 标题关键词正则命中（+15分）
   * - 分类匹配（+10分）
   * - 摘要/内容关键词命中（+3分）
   */
  private int calculateMatchScore(
    KnowledgeArticle article,
    String cleanMessage,
    Set<String> extractedWords,
    Set<String> matchedIntentsKeywords
  ) {
    int score = 0;

    // A. 意图正则库命中
    for (String kw : matchedIntentsKeywords) {
      if (articleContains(article, kw)) {
        score += 18;
      }
    }

    // B. 文章标签（Tags）动态正则匹配
    if (article.getTags() != null && !article.getTags().isBlank()) {
      String[] tags = article.getTags().split("[,，、/|\\s]+");
      for (String tag : tags) {
        String t = tag.trim();
        if (t.length() >= 2) {
          // 动态构建大小写不敏感正则
          Pattern tagPattern = Pattern.compile(Pattern.quote(t), Pattern.CASE_INSENSITIVE);
          if (tagPattern.matcher(cleanMessage).find()) {
            score += 20;
          } else if (t.length() >= 4) {
            // 如「情绪管理」，用户说「情绪」或「管理」
            String sub1 = t.substring(0, 2);
            String sub2 = t.substring(2);
            if (cleanMessage.contains(sub1) && !STOP_WORDS.contains(sub1)) score += 8;
            if (cleanMessage.contains(sub2) && !STOP_WORDS.contains(sub2)) score += 6;
          }
        }
      }
    }

    // C. 文章标题核心词正则匹配
    if (article.getTitle() != null && !article.getTitle().isBlank()) {
      for (String word : extractedWords) {
        if (article.getTitle().contains(word)) {
          score += 15;
        }
      }
    }

    // D. 文章分类（Category）匹配
    if (article.getCategory() != null && !article.getCategory().isBlank()) {
      String cat = article.getCategory().trim();
      if (cleanMessage.contains(cat)) {
        score += 10;
      } else if (cat.length() >= 4) {
        String catSub = cat.substring(0, 2);
        if (cleanMessage.contains(catSub) && !STOP_WORDS.contains(catSub)) {
          score += 6;
        }
      }
    }

    // E. 摘要（Summary）关键词匹配
    if (article.getSummary() != null && !article.getSummary().isBlank()) {
      for (String word : extractedWords) {
        if (article.getSummary().contains(word)) {
          score += 3;
        }
      }
    }

    return score;
  }

  private boolean articleContains(KnowledgeArticle article, String keyword) {
    if (keyword == null || keyword.isBlank()) return false;
    if (article.getTags() != null && article.getTags().contains(keyword)) return true;
    if (article.getTitle() != null && article.getTitle().contains(keyword)) return true;
    if (article.getCategory() != null && article.getCategory().contains(keyword)) return true;
    return false;
  }

  /**
   * 利用正则表达式从中文自然语言中提取 2~6 字的中文词汇，并支持 4 字以上复合词的滑动窗口拆分
   */
  private Set<String> extractChineseWords(String message) {
    Set<String> words = new HashSet<>();
    Matcher matcher = CHINESE_WORD_PATTERN.matcher(message);
    while (matcher.find()) {
      String word = matcher.group();
      if (!STOP_WORDS.contains(word)) {
        words.add(word);
      }
      if (word.length() >= 4) {
        for (int i = 0; i <= word.length() - 2; i += 2) {
          String sub = word.substring(i, i + 2);
          if (!STOP_WORDS.contains(sub)) {
            words.add(sub);
          }
        }
      }
    }
    return words;
  }

  /**
   * 兜底判断：检测是否属于一般性情绪倾诉或心理求助
   */
  private boolean isGeneralEmotionalQuery(String message) {
    return Pattern.compile("(?i)(难受|心情|心烦|不舒服|痛苦|救命|郁闷|压抑|倾诉|聊聊|不知道怎么办|迷茫|烦恼|累|心好累)")
      .matcher(message)
      .find();
  }
}
