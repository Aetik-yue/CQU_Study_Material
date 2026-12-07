package com.cqu.gradecloud.ai;

import com.cqu.gradecloud.ai.vo.ClassDiagnosisVO;
import com.cqu.gradecloud.ai.vo.StudentDiagnosisVO;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.security.RequiresPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

/**
 * AI 智能学业诊断与评语生成控制器（{@code /api/ai/**}）。
 *
 * @author 20240395严浩睿
 */
@Tag(name = "ai-diagnosis", description = "AI 智能学业诊断：个人学业画像/目标GPA推演 + 教学班评语生成")
@RestController
@RequestMapping("/api/ai/diagnosis")
public class AiDiagnosisController {

    private final AiDiagnosisService aiDiagnosisService;

    public AiDiagnosisController(AiDiagnosisService aiDiagnosisService) {
        this.aiDiagnosisService = aiDiagnosisService;
    }

    /**
     * 学生个人学业诊断与目标 GPA 推演（学生查本人；教师/管理员可传 studentId）。
     */
    @Operation(summary = "学生 AI 学业诊断与目标 GPA 推演")
    @GetMapping("/student")
    public Result<StudentDiagnosisVO> diagnoseStudent(
            @RequestParam(value = "studentId", required = false) Long studentId,
            @RequestParam(value = "targetGpa", required = false) BigDecimal targetGpa,
            @RequestParam(value = "plannedCredits", required = false) BigDecimal plannedCredits) {
        return Result.ok(aiDiagnosisService.diagnoseStudent(studentId, targetGpa, plannedCredits));
    }

    /**
     * 教学班 AI 学情诊断与教师评语一键生成。
     */
    @Operation(summary = "教学班 AI 学情诊断与个性化评语生成")
    @GetMapping("/class/{classId}")
    @RequiresPermission("stats:view")
    public Result<ClassDiagnosisVO> diagnoseClass(@PathVariable Long classId) {
        return Result.ok(aiDiagnosisService.diagnoseClass(classId));
    }
}
