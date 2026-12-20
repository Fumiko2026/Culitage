# アプリと DB を動かす EC2 1 台（Docker）。Amazon Linux 2023（ARM）
data "aws_ssm_parameter" "al2023_arm" {
  name = "/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-arm64"
}

resource "aws_instance" "app" {
  ami                    = data.aws_ssm_parameter.al2023_arm.value
  instance_type          = var.instance_type
  subnet_id              = aws_subnet.public.id
  vpc_security_group_ids = [aws_security_group.app.id]
  iam_instance_profile   = aws_iam_instance_profile.app.name

  user_data = templatefile("${path.module}/../ec2/user-data.sh", {
    backups_bucket = aws_s3_bucket.backups.bucket
    region         = var.region
  })
  user_data_replace_on_change = false

  root_block_device {
    volume_type = "gp3"
    volume_size = 20
    encrypted   = true
  }

  # コンテナからも、EC2 の権限（S3、SSM）を使えるようにする（IMDSv2 の応答が、コンテナまで届く高さ）
  metadata_options {
    http_tokens                 = "required"
    http_put_response_hop_limit = 2
  }

  # AMI が新しくなっても、作り直さない（作り直すと DB が消えるため）
  lifecycle {
    ignore_changes = [ami]
  }

  tags = { Name = "culitage-app" }
}
