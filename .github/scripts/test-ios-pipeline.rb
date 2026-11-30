#!/usr/bin/env ruby
require 'yaml'
require 'minitest/autorun'
require 'open3'
require 'tmpdir'
require 'fileutils'

class IOSPipelineTest < Minitest::Test
  def config
    YAML.load_file(File.join(__dir__, '../workflows/ios-pipeline.yml'))
  end

  def selected?(expression, event:, branch: 'dev', target: 'dev', validation: 'skipped', cancelled: false)
    values = {'github.event_name'=>event, 'github.ref'=>"refs/heads/#{branch}", 'inputs.target'=>target, 'needs.validate.result'=>validation}
    code = expression.gsub('always()', 'true').gsub('cancelled()', cancelled.to_s)
    values.each { |key, value| code = code.gsub(key, value.inspect) }
    !!eval(code)
  end

  def test_release_routing_and_failed_validation
    config.fetch('jobs').reject { |key,_| key == 'validate' }.each do |key,job|
      stage = key.delete_prefix('upload-')
      branch = stage == 'prod' ? 'main' : stage
      rule = job.fetch('if')
      assert selected?(rule, event: 'push', branch: branch)
      refute selected?(rule, event: 'pull_request', branch: branch, validation: 'success')
      refute selected?(rule, event: 'push', branch: 'unrelated')
      refute selected?(rule, event: 'push', branch: branch, cancelled: true)
      %w[success failure cancelled skipped].each do |result|
        assert_equal result == 'success', selected?(rule, event: 'workflow_dispatch', target: stage, validation: result)
      end
      refute selected?(rule, event: 'workflow_dispatch', target: 'unrelated', validation: 'success')
      assert_equal false, job.fetch('concurrency').fetch('cancel-in-progress')
    end
    rule = config.fetch('jobs').fetch('validate').fetch('if')
    refute selected?(rule, event: 'push')
    assert selected?(rule, event: 'pull_request')
    assert selected?(rule, event: 'workflow_dispatch')
  end

  def test_successful_compilation_survives_a_ui_test_failure
    steps = config.fetch('jobs').fetch('validate').fetch('steps')
    restore = steps.find { |step| step['id'] == 'simulator-cache' }
    save = steps.find { |step| step['name'] == 'Preserve successful simulator compilation' }
    assert_includes restore.fetch('uses'), 'actions/cache/restore@'
    assert_includes save.fetch('uses'), 'actions/cache/save@'
    assert_includes save.fetch('if'), 'always()'
    assert_includes save.fetch('if'), "steps.simulator-build.outcome == 'success'"
    assert_equal restore.fetch('with').fetch('path'), save.fetch('with').fetch('path')
    assert_includes save.fetch('with').fetch('key'), 'cache-primary-key'
  end

  def test_every_embedded_shell_script_parses
    config.fetch('jobs').each_value do |job|
      job.fetch('steps').each do |step|
        next unless step['run']
        script = step['run'].gsub(/\$\{\{.*?\}\}/m, 'fixture')
        _, error, status = Open3.capture3('bash', '-n', stdin_data: script)
        assert status.success?, "#{step['name']}: #{error}"
      end
    end
  end

  def test_phase_wrapper_preserves_failure_and_full_log
    Dir.mktmpdir do |dir|
      env = {'RUNNER_TEMP'=>dir, 'GITHUB_STEP_SUMMARY'=>File.join(dir,'summary')}
      wrapper = File.join(__dir__, 'ios-run-phase.sh')
      started = Process.clock_gettime(Process::CLOCK_MONOTONIC)
      output, error, status = Open3.capture3(env, 'bash', wrapper, 'fixture', 'bash', '-c', 'echo original-error; exit 17')
      assert_equal 17, status.exitstatus, error
      assert_includes output, 'exit 17'
      assert_includes File.read(File.join(dir,'ios-logs/fixture.log')), 'original-error'
      assert_includes File.read(env['GITHUB_STEP_SUMMARY']), '| fixture |'
      assert_operator Process.clock_gettime(Process::CLOCK_MONOTONIC)-started, :<, 5, 'Heartbeat must not leave a sleeping child holding the log open'
    end
  end

  def test_formatter_cannot_hide_a_failed_build
    Dir.mktmpdir do |dir|
      File.write(File.join(dir,'xcodebuild'), "#!/bin/bash\necho build-failed\nexit 23\n")
      File.write(File.join(dir,'xcbeautify'), "#!/bin/bash\ncat\nexit 0\n")
      FileUtils.chmod(0755, Dir[File.join(dir,'*')])
      env = {'RUNNER_TEMP'=>dir, 'GITHUB_STEP_SUMMARY'=>File.join(dir,'summary'), 'PATH'=>"#{dir}:#{ENV['PATH']}"}
      _, error, status = Open3.capture3(env,'bash',File.join(__dir__,'ios-run-phase.sh'),'build','xcodebuild')
      assert_equal 23, status.exitstatus, error
    end
  end
end
